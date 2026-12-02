package com.trackinv.service;

import com.trackinv.dto.InversisImportPreview;
import com.trackinv.dto.InversisImportPreview.*;
import com.trackinv.dto.InversisImportResult;
import com.trackinv.model.*;
import com.trackinv.repository.AssetRepository;
import com.trackinv.repository.InvestmentTransactionRepository;
import com.trackinv.service.InversisFileParser.Movement;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class InversisImportService {
    private static final String PLATFORM = "MyInvestor";
    private final InversisFileParser parser;
    private final PortfolioContext context;
    private final AssetRepository assets;
    private final InvestmentTransactionRepository transactions;

    public InversisImportService(InversisFileParser parser, PortfolioContext context,
                                 AssetRepository assets, InvestmentTransactionRepository transactions) {
        this.parser = parser; this.context = context; this.assets = assets; this.transactions = transactions;
    }

    @Transactional(readOnly = true)
    public InversisImportPreview preview(MultipartFile file) {
        List<Inspected> inspected = inspect(file);
        return preview(file.getOriginalFilename(), inspected);
    }

    @Transactional
    public InversisImportResult importMovements(MultipartFile file, List<String> confirmedOperationIds, boolean acceptAmountDifferences) {
        List<Inspected> inspected = inspect(file);
        Set<String> confirmed = new HashSet<>(confirmedOperationIds == null ? List.of() : confirmedOperationIds);
        if (!acceptAmountDifferences && inspected.stream().filter(entry -> selected(entry, confirmed))
                .anyMatch(entry -> entry.movement().difference() != null && entry.movement().difference().signum() != 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Revisa las diferencias y confirma que los datos del archivo son correctos antes de importar.");
        }
        Map<String, Asset> selectedAssets = new HashMap<>();
        int created = 0;
        List<InvestmentTransaction> toSave = new ArrayList<>();
        try {
            for (Inspected entry : inspected) {
                if (!selected(entry, confirmed)) continue;
                Movement row = entry.movement();
                Asset asset = entry.asset();
                if (asset == null) {
                    asset = selectedAssets.get(row.isin());
                    if (asset == null) {
                        asset = new Asset(); asset.setPortfolio(context.portfolio()); asset.setName(row.name());
                        asset.setIdentifier(row.isin()); asset.setAssetType(AssetType.FUND);
                        asset.setPlatform(PLATFORM); asset.setCurrency(row.currency());
                        assets.save(asset); selectedAssets.put(row.isin(), asset); created++;
                    }
                }
                InvestmentTransaction transaction = new InvestmentTransaction();
                transaction.setAsset(asset); transaction.setType(TransactionType.BUY);
                transaction.setDate(row.date()); transaction.setTime(LocalTime.MIDNIGHT);
                transaction.setQuantity(row.quantity()); transaction.setUnitPrice(row.unitPrice());
                // The source reports net values, not separate charges. Zero here means no separate charge recorded.
                transaction.setFees(BigDecimal.ZERO.setScale(2)); transaction.setTaxes(BigDecimal.ZERO.setScale(2));
                transaction.setTotalAmount(row.totalAmount()); transaction.setImportReference(reference(row));
                String notes = "Inversis/MyInvestor; operación " + row.operationId() + "; liquidación "
                        + row.settlementDate() + "; netos sin desglose de gastos; hora no informada (00:00).";
                if (row.difference().signum() != 0) notes += "; diferencia revisada " + row.difference().toPlainString() + " " + row.currency();
                transaction.setNotes(notes);
                toSave.add(transaction);
            }
            if (!toSave.isEmpty()) transactions.saveAllAndFlush(toSave);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Los datos han cambiado durante la importación. Vuelve a cargar la vista previa; no se ha guardado este lote.");
        }
        return new InversisImportResult(toSave.size(), created, inspected.size() - toSave.size());
    }

    private List<Inspected> inspect(MultipartFile file) {
        Long portfolioId = context.id();
        List<Movement> parsed = parser.parse(file);
        var existingAssets = assets.findAllByPortfolioId(portfolioId).stream()
                .filter(asset -> PLATFORM.equalsIgnoreCase(asset.getPlatform()) && asset.getIdentifier() != null)
                .collect(Collectors.groupingBy(asset -> asset.getIdentifier().trim().toUpperCase(Locale.ROOT)));
        var existingTransactions = transactions.findAllWithAssetByPortfolioId(portfolioId);
        Map<String, InvestmentTransaction> byReference = existingTransactions.stream().filter(tx -> tx.getImportReference() != null)
                .collect(Collectors.toMap(InvestmentTransaction::getImportReference, tx -> tx));
        var groupedIds = parsed.stream().filter(row -> !row.operationId().isBlank())
                .collect(Collectors.groupingBy(Movement::operationId));
        Map<String, String> currencyByIsin = new HashMap<>();
        Set<String> conflictingCurrencies = new HashSet<>();
        for (Movement row : parsed) {
            if (row.error() != null) continue;
            String previous = currencyByIsin.putIfAbsent(row.isin(), row.currency());
            if (previous != null && !previous.equals(row.currency())) conflictingCurrencies.add(row.isin());
        }
        Set<String> seen = new HashSet<>();
        List<Inspected> result = new ArrayList<>();
        for (Movement row : parsed) {
            Status status = Status.READY;
            String message = null;
            Asset asset = null;
            List<Match> matches = List.of();
            if (row.error() != null) {
                status = row.unsupported() ? Status.UNSUPPORTED : Status.ERROR; message = row.error();
            } else if (conflictingCurrencies.contains(row.isin())) {
                status = Status.ERROR; message = "El mismo ISIN aparece con distintas divisas; revisa estas filas.";
            } else if (groupedIds.get(row.operationId()).stream().anyMatch(other -> !samePayload(row, other))) {
                status = Status.ERROR; message = "El identificador de operación se repite con datos distintos; no se importará ninguna de esas filas.";
            } else if (!seen.add(row.operationId())) {
                status = Status.REPEATED_IN_FILE; message = "Operación repetida dentro del archivo.";
            } else {
                var candidates = existingAssets.getOrDefault(row.isin(), List.of());
                if (candidates.size() > 1) {
                    status = Status.ERROR; message = "Hay varios activos de MyInvestor con este ISIN en la cartera; resuelve la ambigüedad antes de importar.";
                } else if (candidates.size() == 1) {
                    asset = candidates.getFirst();
                    if (!asset.getCurrency().equalsIgnoreCase(row.currency()) || asset.getAssetType() != AssetType.FUND) {
                        status = Status.ERROR; message = "El tipo o la divisa del activo existente no coincide con el fondo del archivo.";
                    }
                }
                if (status == Status.READY) {
                    InvestmentTransaction prior = byReference.get(reference(row));
                    if (prior != null) {
                        boolean identical = prior.getType() == TransactionType.BUY && Objects.equals(prior.getDate(), row.date())
                                && prior.getAsset().getIdentifier() != null && prior.getAsset().getIdentifier().equalsIgnoreCase(row.isin())
                                && prior.getAsset().getCurrency().equalsIgnoreCase(row.currency())
                                && equal(prior.getQuantity(), row.quantity()) && equal(prior.getUnitPrice(), row.unitPrice())
                                && equal(prior.getTotalAmount(), row.totalAmount());
                        status = identical ? Status.ALREADY_IMPORTED : Status.ERROR;
                        message = identical ? "Operación de Inversis ya importada." : "Este identificador ya existe con datos diferentes; no se modificará la operación guardada.";
                    } else {
                        matches = existingTransactions.stream().filter(tx -> possibleMatch(tx, row)).map(tx ->
                                new Match(tx.getId(), tx.getDate(), decimal(tx.getQuantity()), decimal(tx.getTotalAmount()),
                                        tx.isTotalAmountEstimated(), tx.isDateIsOrderDate())).toList();
                        if (!matches.isEmpty()) {
                            status = Status.POSSIBLE_DUPLICATE;
                            message = "Hay compras cercanas con las mismas unidades o importe. Comprueba el historial antes de añadir otra.";
                        }
                    }
                }
            }
            result.add(new Inspected(row, asset, status, message, matches));
        }
        return result;
    }

    private boolean possibleMatch(InvestmentTransaction tx, Movement row) {
        return tx.getType() == TransactionType.BUY && PLATFORM.equalsIgnoreCase(tx.getAsset().getPlatform())
                && row.isin().equalsIgnoreCase(tx.getAsset().getIdentifier())
                && row.currency().equalsIgnoreCase(tx.getAsset().getCurrency())
                && !tx.getDate().isBefore(row.date().minusDays(14)) && !tx.getDate().isAfter(row.date().plusDays(14))
                && (equal(tx.getQuantity(), row.quantity())
                    || tx.getTotalAmount().subtract(row.totalAmount()).abs().compareTo(new BigDecimal("0.01")) <= 0);
    }

    private boolean samePayload(Movement first, Movement second) {
        return Objects.equals(first.date(), second.date()) && Objects.equals(first.settlementDate(), second.settlementDate())
                && first.isin().equals(second.isin()) && first.currency().equals(second.currency())
                && equal(first.quantity(), second.quantity()) && equal(first.unitPrice(), second.unitPrice())
                && equal(first.totalAmount(), second.totalAmount());
    }

    private boolean equal(BigDecimal first, BigDecimal second) { return first != null && second != null && first.compareTo(second) == 0; }
    private boolean selected(Inspected entry, Set<String> confirmed) {
        return entry.status() == Status.READY || entry.status() == Status.POSSIBLE_DUPLICATE
                && confirmed.contains(entry.movement().operationId());
    }
    private String reference(Movement row) { return context.importReference("inversis:myinvestor:" + row.operationId()); }
    private String decimal(BigDecimal value) { return value == null ? null : value.toPlainString(); }

    private InversisImportPreview preview(String fileName, List<Inspected> rows) {
        int ready = count(rows, Status.READY);
        Set<String> newIsins = rows.stream().filter(row -> row.asset() == null && (row.status() == Status.READY || row.status() == Status.POSSIBLE_DUPLICATE))
                .map(row -> row.movement().isin()).collect(Collectors.toSet());
        return new InversisImportPreview(fileName, rows.size(), ready, count(rows, Status.POSSIBLE_DUPLICATE),
                count(rows, Status.ALREADY_IMPORTED) + count(rows, Status.REPEATED_IN_FILE), count(rows, Status.ERROR),
                count(rows, Status.UNSUPPORTED), newIsins.size(), rows.stream().map(entry -> {
                    Movement row = entry.movement();
                    return new Row(row.rowNumber(), row.operationId(), row.operation(), row.date(), row.settlementDate(),
                            row.isin(), row.name(), row.currency(), decimal(row.quantity()), decimal(row.unitPrice()), decimal(row.totalAmount()),
                            decimal(row.calculatedAmount()), decimal(row.difference()),
                            entry.asset() == null ? null : entry.asset().getId(), entry.status(), entry.message(), row.warning(), entry.matches());
                }).toList());
    }

    private int count(List<Inspected> rows, Status status) { return (int) rows.stream().filter(row -> row.status() == status).count(); }
    private record Inspected(Movement movement, Asset asset, Status status, String message, List<Match> matches) { }
}
