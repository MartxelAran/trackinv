package com.trackinv.service;

import com.trackinv.dto.TradeRepublicImportPreview;
import com.trackinv.dto.TradeRepublicImportPreviewRow;
import com.trackinv.dto.TradeRepublicImportResult;
import com.trackinv.model.Asset;
import com.trackinv.model.AssetType;
import com.trackinv.model.InvestmentTransaction;
import com.trackinv.model.TransactionType;
import com.trackinv.repository.AssetRepository;
import com.trackinv.repository.InvestmentTransactionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class TradeRepublicImportService {

    private static final String PLATFORM = "Trade Republic";
    private static final ZoneId DISPLAY_ZONE = ZoneId.of("Europe/Madrid");
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final AssetRepository assetRepository;
    private final InvestmentTransactionRepository transactionRepository;
    private final PortfolioContext portfolioContext;

    public TradeRepublicImportService(AssetRepository assetRepository,
                                     InvestmentTransactionRepository transactionRepository, PortfolioContext portfolioContext) {
        this.assetRepository = assetRepository;
        this.transactionRepository = transactionRepository;
        this.portfolioContext = portfolioContext;
    }

    @Transactional(readOnly = true)
    public TradeRepublicImportPreview preview(MultipartFile file) {
        ParsedFile parsed = parse(file);
        List<TradeRepublicImportPreviewRow> rows = parsed.purchases().stream()
                .map(this::toPreviewRow)
                .toList();
        int importableRows = (int) rows.stream().filter(TradeRepublicImportPreviewRow::importable).count();
        int duplicateRows = (int) rows.stream().filter(TradeRepublicImportPreviewRow::alreadyImported).count();
        return new TradeRepublicImportPreview(
                file.getOriginalFilename(),
                parsed.sourceRows(),
                rows.size(),
                importableRows,
                duplicateRows,
                parsed.savebackRowsSkipped(),
                parsed.migrationRowsSkipped(),
                parsed.otherRowsSkipped(),
                rows
        );
    }

    @Transactional
    public TradeRepublicImportResult importPurchases(MultipartFile file) {
        ParsedFile parsed = parse(file);
        Map<String, Asset> assets = new HashMap<>();
        List<InvestmentTransaction> transactions = new ArrayList<>();
        int skippedRows = parsed.sourceRows() - parsed.purchases().size();

        for (ParsedPurchase purchase : parsed.purchases()) {
            if (!purchase.importable()) {
                skippedRows++;
                continue;
            }

            Asset asset = purchase.asset();
            if (asset == null) {
                asset = assets.computeIfAbsent(purchase.identifier(), ignored -> createAsset(purchase));
            }

            InvestmentTransaction transaction = new InvestmentTransaction();
            transaction.setAsset(asset);
            transaction.setType(TransactionType.BUY);
            transaction.setDate(purchase.dateTime().toLocalDate());
            transaction.setTime(purchase.dateTime().toLocalTime());
            transaction.setQuantity(purchase.quantity());
            transaction.setUnitPrice(purchase.unitPrice());
            transaction.setFees(purchase.fees());
            transaction.setTaxes(purchase.taxes());
            transaction.setTotalAmount(purchase.totalAmount());
            transaction.setTotalAmountEstimated(false);
            transaction.setDateIsOrderDate(false);
            transaction.setImportReference(purchase.importReference());
            transaction.setNotes("Imported from Trade Republic transaction CSV");
            transactions.add(transaction);
        }

        if (!assets.isEmpty()) {
            assetRepository.saveAll(assets.values());
        }
        transactionRepository.saveAll(transactions);
        return new TradeRepublicImportResult(
                transactions.size(), assets.size(), skippedRows);
    }

    private ParsedFile parse(MultipartFile file) {
        portfolioContext.id();
        if (file == null || file.isEmpty()) {
            throw badRequest("Selecciona un CSV de Trade Republic no vacío");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException exception) {
            throw badRequest("No se pudo leer el CSV");
        }

        String content = new String(bytes, StandardCharsets.UTF_8);
        if (!content.isEmpty() && content.charAt(0) == '\uFEFF') {
            content = content.substring(1);
        }
        List<List<String>> records = parseCsv(content);
        if (records.size() < 2) {
            throw badRequest("El CSV debe tener cabecera y al menos una fila");
        }
        Map<String, Integer> columns = headerIndexes(records.get(0));
        List<ParsedPurchase> purchases = new ArrayList<>();
        Set<String> seenReferences = new HashSet<>();
        int savebackSkipped = 0;
        int migrationsSkipped = 0;
        int otherSkipped = 0;
        int sourceRows = 0;

        for (int index = 1; index < records.size(); index++) {
            List<String> row = records.get(index);
            if (row.size() == 1 && row.get(0).isBlank()) {
                continue;
            }
            sourceRows++;
            String type = safeValue(row, columns, "type").toUpperCase(Locale.ROOT);
            if ("BENEFITS_SAVEBACK".equals(type)) {
                savebackSkipped++;
                continue;
            }
            if ("MIGRATION".equals(type)) {
                migrationsSkipped++;
                continue;
            }
            if (!"BUY".equals(type)) {
                otherSkipped++;
                continue;
            }

            purchases.add(parsePurchase(index + 1, row, columns, seenReferences));
        }

        return new ParsedFile(sourceRows, purchases, savebackSkipped, migrationsSkipped, otherSkipped);
    }

    private ParsedPurchase parsePurchase(int rowNumber, List<String> row,
                                         Map<String, Integer> columns, Set<String> seenReferences) {
        String transactionId = safeValue(row, columns, "transaction_id");
        String legacyReference = "tr:" + sha256(transactionId.getBytes(StandardCharsets.UTF_8)).substring(0, 48);
        String importReference = portfolioContext.importReference(legacyReference);
        try {
            String assetClass = value(row, columns, "asset_class").toUpperCase(Locale.ROOT);
            AssetType type = switch (assetClass) {
                case "STOCK" -> AssetType.STOCK;
                case "FUND" -> AssetType.FUND;
                case "ETF" -> AssetType.ETF;
                case "CRYPTO" -> AssetType.CRYPTO;
                default -> AssetType.OTHER;
            };
            String name = value(row, columns, "name");
            String identifier = value(row, columns, "symbol").toUpperCase(Locale.ROOT);
            String currency = value(row, columns, "currency").toUpperCase(Locale.ROOT);
            if (assetClass.isBlank() || name.isBlank() || identifier.isBlank() || transactionId.isBlank()) {
                throw new IllegalArgumentException("Faltan la clase, el nombre, el identificador o el ID de transacción");
            }
            if (name.length() > 255 || identifier.length() > 255) {
                throw new IllegalArgumentException("El nombre o el identificador supera los 255 caracteres");
            }
            if (!"EUR".equals(currency)) {
                throw new IllegalArgumentException("La moneda debe ser EUR para este importador");
            }

            BigDecimal quantity = parseDecimal(value(row, columns, "shares"))
                    .setScale(8, RoundingMode.UNNECESSARY);
            BigDecimal unitPrice = parseDecimal(value(row, columns, "price"))
                    .setScale(8, RoundingMode.UNNECESSARY);
            BigDecimal sourceAmount = parseDecimal(value(row, columns, "amount")).abs()
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal fees = parseOptionalDecimal(value(row, columns, "fee"))
                    .abs().setScale(2, RoundingMode.HALF_UP);
            BigDecimal taxes = parseOptionalDecimal(value(row, columns, "tax"))
                    .abs().setScale(2, RoundingMode.HALF_UP);
            BigDecimal calculatedGross = quantity.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
            if (quantity.signum() <= 0 || unitPrice.signum() <= 0) {
                throw new IllegalArgumentException("Las unidades y el precio deben ser mayores que cero");
            }
            int amountComparison = sourceAmount.compareTo(calculatedGross);
            // Bond bookings may include accrued interest in amount, separately from fees and taxes.
            if (sourceAmount.signum() <= 0 || (amountComparison != 0 && !("BOND".equals(assetClass) && amountComparison > 0))) {
                throw new IllegalArgumentException("El importe no coincide con unidades × precio");
            }

            ZonedDateTime dateTime = Instant.parse(value(row, columns, "datetime"))
                    .atZone(DISPLAY_ZONE);
            boolean alreadyImported = transactionRepository.existsByImportReferenceInAndAssetPortfolioId(
                    List.of(importReference, legacyReference), portfolioContext.id());
            List<Asset> matchingAssets = assetRepository
                    .findAllByIdentifierIgnoreCaseAndPlatformIgnoreCaseAndPortfolioId(identifier, PLATFORM, portfolioContext.id());
            if (!alreadyImported && matchingAssets.size() > 1) {
                throw new IllegalArgumentException("Hay varios activos de Trade Republic con el mismo identificador");
            }
            Asset asset = matchingAssets.size() == 1 ? matchingAssets.getFirst() : null;
            if (!alreadyImported && asset != null && !currency.equals(asset.getCurrency())) {
                throw new IllegalArgumentException("La divisa de la compra no coincide con la del activo existente");
            }
            BigDecimal totalAmount = sourceAmount.add(fees).add(taxes);
            if (quantity.precision() > 20 || unitPrice.precision() > 20 || totalAmount.precision() > 20) {
                throw new IllegalArgumentException("Las unidades, el precio o el importe exceden la precisión admitida");
            }
            boolean repeated = !seenReferences.add(importReference);
            String message = alreadyImported ? "Esta operación ya se había importado"
                    : repeated ? "El ID de transacción ya aparece en este archivo" : null;

            return new ParsedPurchase(
                    rowNumber, dateTime, name, identifier, asset == null ? type : asset.getAssetType(),
                    currency, quantity, unitPrice, fees, taxes, totalAmount, asset, importReference,
                    !alreadyImported && !repeated, alreadyImported, message);
        } catch (IllegalArgumentException | ArithmeticException | DateTimeParseException exception) {
            return ParsedPurchase.skipped(rowNumber,
                    safeValue(row, columns, "name"), safeValue(row, columns, "symbol"),
                    importReference, exception.getMessage());
        }
    }

    private Asset createAsset(ParsedPurchase purchase) {
        Asset asset = new Asset();
        asset.setPortfolio(portfolioContext.portfolio());
        asset.setName(purchase.name());
        asset.setIdentifier(purchase.identifier());
        asset.setAssetType(purchase.assetType());
        asset.setPlatform(PLATFORM);
        asset.setCurrency(purchase.currency());
        return asset;
    }

    private Map<String, Integer> headerIndexes(List<String> headers) {
        Map<String, Integer> indexes = new HashMap<>();
        for (int index = 0; index < headers.size(); index++) {
            indexes.put(headers.get(index).trim().toLowerCase(Locale.ROOT), index);
        }
        for (String header : List.of("datetime", "type", "asset_class", "name", "symbol",
                "shares", "price", "amount", "fee", "tax", "currency", "transaction_id")) {
            if (!indexes.containsKey(header)) {
                throw badRequest("El CSV no contiene la columna requerida: " + header);
            }
        }
        return indexes;
    }

    private List<List<String>> parseCsv(String content) {
        List<List<String>> records = new ArrayList<>();
        List<String> record = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < content.length(); index++) {
            char current = content.charAt(index);
            if (quoted) {
                if (current == '"' && index + 1 < content.length() && content.charAt(index + 1) == '"') {
                    field.append('"');
                    index++;
                } else if (current == '"') {
                    quoted = false;
                } else {
                    field.append(current);
                }
            } else if (current == '"' && field.length() == 0) {
                quoted = true;
            } else if (current == ',') {
                record.add(field.toString());
                field.setLength(0);
            } else if (current == '\r' || current == '\n') {
                record.add(field.toString());
                field.setLength(0);
                if (!(record.size() == 1 && record.get(0).isEmpty())) {
                    records.add(record);
                }
                record = new ArrayList<>();
                if (current == '\r' && index + 1 < content.length() && content.charAt(index + 1) == '\n') {
                    index++;
                }
            } else {
                field.append(current);
            }
        }
        if (quoted) {
            throw badRequest("El CSV contiene un campo entrecomillado sin cerrar");
        }
        if (field.length() > 0 || !record.isEmpty()) {
            record.add(field.toString());
            records.add(record);
        }
        return records;
    }

    private String value(List<String> row, Map<String, Integer> columns, String column) {
        int index = columns.get(column);
        if (index >= row.size()) {
            throw new IllegalArgumentException("Falta el valor de " + column);
        }
        return row.get(index).trim();
    }

    private String safeValue(List<String> row, Map<String, Integer> columns, String column) {
        Integer index = columns.get(column);
        return index != null && index < row.size() ? row.get(index).trim() : "";
    }

    private BigDecimal parseOptionalDecimal(String value) {
        return value.isBlank() ? ZERO : parseDecimal(value);
    }

    private BigDecimal parseDecimal(String value) {
        String normalized = value.trim().replace(" ", "");
        if (normalized.isEmpty() || !normalized.matches("[+-]?\\d+(\\.\\d+)?")) {
            throw new IllegalArgumentException("Formato numérico no válido");
        }
        return new BigDecimal(normalized);
    }

    private TradeRepublicImportPreviewRow toPreviewRow(ParsedPurchase purchase) {
        return new TradeRepublicImportPreviewRow(
                purchase.rowNumber(),
                purchase.dateTimeText(),
                purchase.name(),
                purchase.identifier(),
                purchase.assetType(),
                decimalText(purchase.quantity()),
                decimalText(purchase.unitPrice()),
                decimalText(purchase.totalAmount()),
                decimalText(purchase.fees()),
                decimalText(purchase.taxes()),
                purchase.asset() != null,
                purchase.alreadyImported(),
                purchase.importable(),
                purchase.message()
        );
    }

    private String decimalText(BigDecimal value) {
        return value == null ? null : value.toPlainString();
    }

    private String sha256(byte[] value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private record ParsedFile(int sourceRows, List<ParsedPurchase> purchases,
                              int savebackRowsSkipped, int migrationRowsSkipped, int otherRowsSkipped) {
    }

    private record ParsedPurchase(
            int rowNumber,
            ZonedDateTime parsedDateTime,
            String name,
            String identifier,
            AssetType assetType,
            String currency,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal fees,
            BigDecimal taxes,
            BigDecimal totalAmount,
            Asset asset,
            String importReference,
            boolean importable,
            boolean alreadyImported,
            String message
    ) {
        static ParsedPurchase skipped(int rowNumber, String name, String identifier,
                                      String importReference, String message) {
            return new ParsedPurchase(rowNumber, null, name, identifier, null, null,
                    null, null, null, null, null, null, importReference, false, false, message);
        }

        String dateTimeText() {
            return parsedDateTime == null ? "" : parsedDateTime.toLocalDateTime().toString();
        }

        java.time.LocalDateTime dateTime() {
            return parsedDateTime.toLocalDateTime();
        }
    }
}
