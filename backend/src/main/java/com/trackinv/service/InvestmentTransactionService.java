package com.trackinv.service;

import com.trackinv.dto.TransactionRequest;
import com.trackinv.dto.TransactionResponse;
import com.trackinv.model.Asset;
import com.trackinv.model.InvestmentTransaction;
import com.trackinv.model.TransactionType;
import com.trackinv.repository.AssetRepository;
import com.trackinv.repository.InvestmentTransactionRepository;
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

    public InvestmentTransactionService(InvestmentTransactionRepository transactionRepository,
                                        AssetRepository assetRepository) {
        this.transactionRepository = transactionRepository;
        this.assetRepository = assetRepository;
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> findAll() {
        return transactionRepository.findAllByOrderByDateDescTimeDescIdDesc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> findByAssetId(Long assetId) {
        if (!assetRepository.existsById(assetId)) {
            throw notFound("Asset not found");
        }
        return transactionRepository.findByAssetIdOrderByDateDescTimeDescIdDesc(assetId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public TransactionResponse findById(Long id) {
        return toResponse(getTransaction(id));
    }

    @Transactional
    public TransactionResponse create(TransactionRequest request) {
        Asset asset = getAsset(request.assetId());
        InvestmentTransaction transaction = new InvestmentTransaction();
        apply(request, asset, transaction);
        validatePosition(transaction, null);
        return toResponse(transactionRepository.save(transaction));
    }

    @Transactional
    public TransactionResponse update(Long id, TransactionRequest request) {
        InvestmentTransaction transaction = getTransaction(id);
        Asset asset = getAsset(request.assetId());
        apply(request, asset, transaction);
        validatePosition(transaction, id);
        return toResponse(transactionRepository.save(transaction));
    }

    @Transactional
    public void delete(Long id) {
        transactionRepository.delete(getTransaction(id));
    }

    private void apply(TransactionRequest request, Asset asset, InvestmentTransaction transaction) {
        BigDecimal fees = request.fees() == null ? ZERO : request.fees();
        BigDecimal taxes = request.taxes() == null ? ZERO : request.taxes();
        transaction.setAsset(asset);
        transaction.setType(request.type());
        transaction.setDate(request.date());
        transaction.setTime(request.time());
        transaction.setNotes(request.notes() == null ? null : request.notes().trim());

        switch (request.type()) {
            case BUY, SELL -> applyTrade(request, fees, taxes, transaction);
            case DIVIDEND -> applyDividend(request, fees, taxes, transaction);
            case FEE -> applyFee(request, taxes, transaction);
        }
    }

    private void applyTrade(TransactionRequest request, BigDecimal fees, BigDecimal taxes,
                            InvestmentTransaction transaction) {
        require(request.quantity() != null && request.unitPrice() != null,
                "BUY and SELL require quantity and unitPrice");
        require(request.amount() == null,
                "amount must be omitted for BUY and SELL; it is calculated by the server");

        BigDecimal grossAmount = money(request.quantity().multiply(request.unitPrice()));
        BigDecimal totalAmount = request.type() == TransactionType.BUY
                ? grossAmount.add(fees).add(taxes)
                : grossAmount.subtract(fees).subtract(taxes);
        require(totalAmount.signum() > 0, "fees and taxes must be less than the gross sale amount");

        transaction.setQuantity(request.quantity());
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
        require(request.amount().compareTo(fees) > 0,
                "dividend amount must be greater than its fees");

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

    private void validatePosition(InvestmentTransaction candidate, Long excludedId) {
        List<InvestmentTransaction> transactions = new ArrayList<>(
                transactionRepository.findByAssetIdOrderByDateAscTimeAscIdAsc(candidate.getAsset().getId()));
        if (excludedId != null) {
            transactions.removeIf(transaction -> excludedId.equals(transaction.getId()));
        }
        transactions.add(candidate);
        transactions.sort(Comparator.comparing(InvestmentTransaction::getDate)
                .thenComparing(InvestmentTransaction::getTime)
                .thenComparing(transaction -> transaction.getId() == null
                        ? Long.MAX_VALUE : transaction.getId()));

        BigDecimal available = ZERO;
        for (InvestmentTransaction transaction : transactions) {
            if (transaction.getType() == TransactionType.BUY) {
                available = available.add(transaction.getQuantity());
            } else if (transaction.getType() == TransactionType.SELL) {
                if (transaction.getQuantity().compareTo(available) > 0) {
                    throw badRequest("A sale cannot exceed the available position at "
                            + transaction.getDate() + " " + transaction.getTime());
                }
                available = available.subtract(transaction.getQuantity());
            }
        }
    }

    private Asset getAsset(Long id) {
        return assetRepository.findById(id).orElseThrow(() -> notFound("Asset not found"));
    }

    private InvestmentTransaction getTransaction(Long id) {
        return transactionRepository.findById(id).orElseThrow(() -> notFound("Transaction not found"));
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
