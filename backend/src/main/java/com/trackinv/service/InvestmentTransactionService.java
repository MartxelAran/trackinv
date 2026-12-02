package com.trackinv.service;

import com.trackinv.dto.TransactionRequest;
import com.trackinv.dto.TransactionResponse;
import com.trackinv.dto.TransactionPreviewResponse;
import com.trackinv.dto.TransactionEditDetails;
import com.trackinv.dto.TransactionEditPreview;
import com.trackinv.model.Asset;
import com.trackinv.model.InvestmentTransaction;
import com.trackinv.model.TransactionType;
import com.trackinv.repository.AssetRepository;
import com.trackinv.repository.InvestmentTransactionRepository;
import com.trackinv.repository.ContributionCompletionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class InvestmentTransactionService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final int MONEY_SCALE = 2;
    private static final RoundingMode MONEY_ROUNDING = RoundingMode.HALF_UP;

    private final InvestmentTransactionRepository transactionRepository;
    private final AssetRepository assetRepository;
    private final PortfolioContext portfolioContext;
    private final ContributionCompletionRepository completions;

    public InvestmentTransactionService(InvestmentTransactionRepository transactionRepository,
                                        AssetRepository assetRepository, PortfolioContext portfolioContext,
                                        ContributionCompletionRepository completions) {
        this.transactionRepository = transactionRepository;
        this.assetRepository = assetRepository;
        this.portfolioContext = portfolioContext;
        this.completions = completions;
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> findAll() {
        return transactionRepository.findAllByAssetPortfolioIdOrderByDateDescTimeDescIdDesc(portfolioContext.id()).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> findByAssetId(Long assetId) {
        getAsset(assetId);
        return transactionRepository.findByAssetIdOrderByDateDescTimeDescIdDesc(assetId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public TransactionResponse findById(Long id) {
        return toResponse(getTransaction(id));
    }

    @Transactional(readOnly = true)
    public TransactionEditDetails editDetails(Long id) {
        var transaction = getTransaction(id);
        BigDecimal gross = transaction.getType() == TransactionType.DIVIDEND
                ? transaction.getTotalAmount().add(transaction.getFees()).add(transaction.getTaxes())
                : transaction.getType() == TransactionType.FEE ? transaction.getTotalAmount() : null;
        return new TransactionEditDetails(TransactionPreviewResponse.from(toResponse(transaction)), gross == null ? null : gross.toPlainString());
    }

    @Transactional(readOnly = true)
    public TransactionEditPreview previewUpdate(Long id, TransactionRequest request) {
        var original = getTransaction(id);
        var candidate = prepareUpdate(original, request);
        BigDecimal difference = candidate.getTotalAmount().subtract(original.getTotalAmount());
        return new TransactionEditPreview(TransactionPreviewResponse.from(toResponse(original)),
                TransactionPreviewResponse.from(toResponse(candidate)), difference.toPlainString(), difference.signum() != 0);
    }

    @Transactional
    public TransactionResponse create(TransactionRequest request) {
        InvestmentTransaction transaction = prepare(request);
        return toResponse(transactionRepository.save(transaction));
    }

    @Transactional(readOnly = true)
    public TransactionResponse preview(TransactionRequest request) {
        return toResponse(prepare(request));
    }

    private InvestmentTransaction prepare(TransactionRequest request) {
        Asset asset = getAsset(request.assetId());
        InvestmentTransaction transaction = new InvestmentTransaction();
        apply(request, asset, transaction);
        validatePosition(asset.getId(), transaction, null);
        return transaction;
    }

    @Transactional
    public TransactionResponse update(Long id, TransactionRequest request) {
        InvestmentTransaction transaction = getTransaction(id);
        InvestmentTransaction candidate = prepareUpdate(transaction, request);
        if (!sameEconomics(transaction, candidate) || !transaction.getDate().equals(candidate.getDate())
                || transaction.isTotalAmountEstimated() != candidate.isTotalAmountEstimated()
                || transaction.isDateIsOrderDate() != candidate.isDateIsOrderDate()) {
            completions.deleteByTransactionId(id);
        }
        apply(request, candidate.getAsset(), transaction);
        transaction.setTotalAmount(candidate.getTotalAmount());
        return toResponse(transactionRepository.save(transaction));
    }

    private InvestmentTransaction prepareUpdate(InvestmentTransaction transaction, TransactionRequest request) {
        Asset asset = getAsset(request.assetId());
        InvestmentTransaction candidate = new InvestmentTransaction();
        candidate.setTotalAmountEstimated(transaction.isTotalAmountEstimated());
        candidate.setDateIsOrderDate(transaction.isDateIsOrderDate());
        apply(request, asset, candidate);
        // Imports may intentionally preserve a reported net differing from units × price by cents.
        // Metadata-only corrections must never silently replace that net with a recalculation.
        if ((candidate.getType() == TransactionType.BUY || candidate.getType() == TransactionType.SELL)
                && sameTradeInputs(transaction, candidate)) candidate.setTotalAmount(transaction.getTotalAmount());
        if (!transaction.getAsset().getId().equals(asset.getId())) {
            validatePosition(transaction.getAsset().getId(), null, transaction.getId());
        }
        validatePosition(asset.getId(), candidate, transaction.getId());
        return candidate;
    }

    @Transactional
    public void delete(Long id) {
        InvestmentTransaction transaction = getTransaction(id);
        validatePosition(transaction.getAsset().getId(), null, id);
        completions.deleteByTransactionId(id);
        transactionRepository.delete(transaction);
    }

    private void apply(TransactionRequest request, Asset asset, InvestmentTransaction transaction) {
        BigDecimal fees = request.fees() == null ? ZERO : request.fees();
        BigDecimal taxes = request.taxes() == null ? ZERO : request.taxes();
        transaction.setAsset(asset);
        transaction.setType(request.type());
        transaction.setDate(request.date());
        transaction.setTime(request.time());
        transaction.setNotes(request.notes() == null ? null : request.notes().trim());
        if (request.totalAmountEstimated() != null) transaction.setTotalAmountEstimated(request.totalAmountEstimated());
        if (request.dateIsOrderDate() != null) transaction.setDateIsOrderDate(request.dateIsOrderDate());

        switch (request.type()) {
            case BUY, SELL -> applyTrade(request, fees, taxes, transaction);
            case DIVIDEND -> applyDividend(request, fees, taxes, transaction);
            case FEE -> applyFee(request, taxes, transaction);
        }
    }

    private void applyTrade(TransactionRequest request, BigDecimal fees, BigDecimal taxes,
                            InvestmentTransaction transaction) {
        require(request.unitPrice() != null && request.unitPrice().signum() > 0,
                "BUY and SELL require a positive unitPrice");
        BigDecimal quantity;
        BigDecimal totalAmount;
        if (request.type() == TransactionType.BUY && request.amount() != null) {
            require(request.quantity() == null, "Provide either quantity or total spent, not both");
            totalAmount = money(request.amount());
            BigDecimal invested = totalAmount.subtract(fees).subtract(taxes);
            require(invested.signum() > 0, "Total spent must exceed fees and taxes");
            quantity = invested.divide(request.unitPrice(), 8, MONEY_ROUNDING);
            require(quantity.signum() > 0 && quantity.precision() - quantity.scale() <= 12,
                    "Calculated quantity is outside the supported range; enter the executed units instead");
            require(money(quantity.multiply(request.unitPrice())).compareTo(money(invested)) == 0,
                    "Total spent cannot be represented with eight quantity decimals; enter the executed units instead");
        } else {
            require(request.quantity() != null && request.quantity().signum() > 0,
                    "BUY and SELL require a positive quantity");
            require(request.amount() == null, "Total spent is only supported for BUY");
            quantity = request.quantity();
            BigDecimal grossAmount = money(quantity.multiply(request.unitPrice()));
            totalAmount = request.type() == TransactionType.BUY
                    ? grossAmount.add(fees).add(taxes)
                    : grossAmount.subtract(fees).subtract(taxes);
        }
        require(totalAmount.signum() > 0, "fees and taxes must be less than the gross sale amount");

        transaction.setQuantity(quantity);
        transaction.setUnitPrice(request.unitPrice());
        transaction.setFees(money(fees));
        transaction.setTaxes(money(taxes));
        transaction.setTotalAmount(money(totalAmount));
    }

    private void applyDividend(TransactionRequest request, BigDecimal fees, BigDecimal taxes,
                               InvestmentTransaction transaction) {
        require(request.amount() != null, "DIVIDEND requires a gross amount");
        require(request.quantity() == null && request.unitPrice() == null,
                "quantity and unitPrice must be omitted for DIVIDEND");
        require(request.amount().compareTo(fees.add(taxes)) > 0,
                "dividend amount must be greater than its fees and taxes");

        transaction.setQuantity(null);
        transaction.setUnitPrice(null);
        transaction.setFees(money(fees));
        transaction.setTaxes(money(taxes));
        transaction.setTotalAmount(money(request.amount().subtract(fees).subtract(taxes)));
    }

    private void applyFee(TransactionRequest request, BigDecimal taxes,
                          InvestmentTransaction transaction) {
        require(request.amount() != null, "FEE requires an amount");
        require(request.quantity() == null && request.unitPrice() == null
                        && (request.fees() == null || request.fees().signum() == 0)
                        && taxes.signum() == 0,
                "FEE uses amount only; omit quantity, unitPrice and fees");

        transaction.setQuantity(null);
        transaction.setUnitPrice(null);
        transaction.setFees(money(request.amount()));
        transaction.setTaxes(money(ZERO));
        transaction.setTotalAmount(money(request.amount()));
    }

    private void validatePosition(Long assetId, InvestmentTransaction candidate, Long excludedId) {
        List<InvestmentTransaction> transactions = new ArrayList<>(
                transactionRepository.findByAssetIdOrderByDateAscTimeAscIdAsc(assetId));
        if (excludedId != null) {
            transactions.removeIf(transaction -> excludedId.equals(transaction.getId()));
        }
        if (candidate != null) {
            transactions.add(candidate);
        }
        transactions.sort(Comparator.comparing(InvestmentTransaction::getDate)
                .thenComparing(InvestmentTransaction::getTime)
                .thenComparing(transaction -> transaction == candidate
                        ? (excludedId == null ? Long.MAX_VALUE : excludedId)
                        : transaction.getId()));

        BigDecimal available = ZERO;
        boolean quantityComplete = true;
        for (InvestmentTransaction transaction : transactions) {
            if (transaction.getType() == TransactionType.BUY) {
                if (transaction.getQuantity() == null) {
                    quantityComplete = false;
                } else {
                    available = available.add(transaction.getQuantity());
                }
            } else if (transaction.getType() == TransactionType.SELL) {
                require(quantityComplete && transaction.getQuantity() != null,
                        "Cannot validate a sale while historical trade quantities are missing");
                if (transaction.getQuantity().compareTo(available) > 0) {
                    throw badRequest("A sale cannot exceed the available position at "
                            + transaction.getDate() + " " + transaction.getTime());
                }
                available = available.subtract(transaction.getQuantity());
            }
        }
    }

    private Asset getAsset(Long id) {
        return assetRepository.findByIdAndPortfolioId(id, portfolioContext.id()).orElseThrow(() -> notFound("Asset not found"));
    }

    private boolean sameTradeInputs(InvestmentTransaction first, InvestmentTransaction second) {
        return first.getAsset().getId().equals(second.getAsset().getId()) && first.getType() == second.getType()
                && equal(first.getQuantity(), second.getQuantity()) && equal(first.getUnitPrice(), second.getUnitPrice())
                && equal(first.getFees(), second.getFees()) && equal(first.getTaxes(), second.getTaxes());
    }
    private boolean sameEconomics(InvestmentTransaction first, InvestmentTransaction second) {
        return sameTradeInputs(first, second) && equal(first.getTotalAmount(), second.getTotalAmount());
    }
    private boolean equal(BigDecimal first, BigDecimal second) {
        return first == null ? second == null : second != null && first.compareTo(second) == 0;
    }

    private InvestmentTransaction getTransaction(Long id) {
        return transactionRepository.findByIdAndAssetPortfolioId(id, portfolioContext.id()).orElseThrow(() -> notFound("Transaction not found"));
    }

    private BigDecimal money(BigDecimal amount) {
        BigDecimal rounded = amount.setScale(MONEY_SCALE, MONEY_ROUNDING);
        if (rounded.precision() > 20) {
            throw badRequest("Calculated amount exceeds the supported monetary precision");
        }
        return rounded;
    }

    private void require(boolean condition, String message) {
        if (!condition) {
            throw badRequest(message);
        }
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    private TransactionResponse toResponse(InvestmentTransaction transaction) {
        return new TransactionResponse(
                transaction.getId(),
                transaction.getAsset().getId(),
                transaction.getAsset().getName(),
                transaction.getType(),
                transaction.getDate(),
                transaction.getTime(),
                transaction.getQuantity(),
                transaction.getUnitPrice(),
                transaction.getFees(),
                transaction.getTaxes(),
                transaction.getTotalAmount(),
                transaction.isTotalAmountEstimated(),
                transaction.isDateIsOrderDate(),
                transaction.getNotes()
        );
    }
}
