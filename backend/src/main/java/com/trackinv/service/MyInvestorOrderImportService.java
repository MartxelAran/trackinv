package com.trackinv.service;

import com.trackinv.dto.MyInvestorOrderImportResult;
import com.trackinv.dto.MyInvestorOrderPreview;
import com.trackinv.dto.MyInvestorOrderPreviewRow;
import com.trackinv.model.Asset;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class MyInvestorOrderImportService {

    private static final String PLATFORM = "MyInvestor";
    private static final String COMPLETED_STATUS = "Finalizada";
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final Pattern CURRENCY_CODE = Pattern.compile("(?i)(EUR|€)");

    private final AssetRepository assetRepository;
    private final InvestmentTransactionRepository transactionRepository;
    private final PortfolioContext portfolioContext;

    public MyInvestorOrderImportService(AssetRepository assetRepository,
                                       InvestmentTransactionRepository transactionRepository, PortfolioContext portfolioContext) {
        this.assetRepository = assetRepository;
        this.transactionRepository = transactionRepository;
        this.portfolioContext = portfolioContext;
    }

    @Transactional(readOnly = true)
    public MyInvestorOrderPreview preview(MultipartFile file) {
        ParsedFile parsedFile = parse(file);
        List<MyInvestorOrderPreviewRow> rows = parsedFile.rows().stream()
                .map(this::toPreviewRow)
                .toList();
        int importableRows = (int) rows.stream().filter(MyInvestorOrderPreviewRow::importable).count();
        return new MyInvestorOrderPreview(
                file.getOriginalFilename(), rows.size(), importableRows, rows.size() - importableRows, rows);
    }

    @Transactional
    public MyInvestorOrderImportResult importOrders(MultipartFile file) {
        ParsedFile parsedFile = parse(file);
        List<InvestmentTransaction> transactions = new ArrayList<>();
        int skippedRows = 0;

        for (ParsedOrder order : parsedFile.rows()) {
            if (!order.importable()) {
                skippedRows++;
                continue;
            }

            InvestmentTransaction transaction = new InvestmentTransaction();
            transaction.setAsset(order.asset());
            transaction.setType(TransactionType.BUY);
            transaction.setDate(order.date());
            transaction.setTime(order.time());
            transaction.setQuantity(order.quantity());
            transaction.setUnitPrice(order.estimatedAmount().divide(order.quantity(), 8, RoundingMode.HALF_UP));
            transaction.setFees(ZERO.setScale(2));
            transaction.setTotalAmount(order.estimatedAmount());
            transaction.setTotalAmountEstimated(true);
            transaction.setDateIsOrderDate(true);
            transaction.setImportReference(order.importReference());
            transaction.setNotes("MyInvestor order CSV import; estimated amount");
            transactions.add(transaction);
        }

        transactionRepository.saveAll(transactions);
        return new MyInvestorOrderImportResult(transactions.size(), skippedRows);
    }

    private ParsedFile parse(MultipartFile file) {
        portfolioContext.id();
        if (file == null || file.isEmpty()) {
            throw badRequest("Select a non-empty CSV file");
        }

        byte[] fileBytes;
        try {
            fileBytes = file.getBytes();
        } catch (IOException exception) {
            throw badRequest("Could not read the uploaded CSV file");
        }

        String content = new String(fileBytes, StandardCharsets.UTF_8);
        if (!content.isEmpty() && content.charAt(0) == '\uFEFF') {
            content = content.substring(1);
        }
        List<List<String>> records = parseSemicolonCsv(content);
        if (records.size() < 2) {
            throw badRequest("CSV must include a header and at least one order row");
        }

        Map<String, Integer> columns = headerIndexes(records.get(0));
        String fileHash = sha256(fileBytes);
        List<ParsedOrder> parsedRows = new ArrayList<>();
        for (int index = 1; index < records.size(); index++) {
            List<String> values = records.get(index);
            if (values.size() == 1 && values.get(0).isBlank()) {
                continue;
            }
            parsedRows.add(parseOrder(index + 1, values, columns, fileHash));
        }
        return new ParsedFile(parsedRows);
    }

    private Map<String, Integer> headerIndexes(List<String> headers) {
        Map<String, Integer> indexes = new java.util.HashMap<>();
        for (int index = 0; index < headers.size(); index++) {
            indexes.put(headers.get(index).trim().toLowerCase(Locale.ROOT), index);
        }

        requireColumn(indexes, "fecha de la orden");
        requireColumn(indexes, "isin");
        requireColumn(indexes, "importe estimado");
        requireColumn(indexes, "nº de participaciones");
        requireColumn(indexes, "estado");
        return indexes;
    }

    private void requireColumn(Map<String, Integer> indexes, String name) {
        if (!indexes.containsKey(name)) {
            throw badRequest("CSV is missing the required column: " + name);
        }
    }

    private ParsedOrder parseOrder(int rowNumber, List<String> values,
                                   Map<String, Integer> columns, String fileHash) {
        String status = safeValue(values, columns, "estado");
        String isin = safeValue(values, columns, "isin").toUpperCase(Locale.ROOT);
        String orderDateText = safeValue(values, columns, "fecha de la orden");
        String legacyReference = sha256((fileHash + ":" + rowNumber).getBytes(StandardCharsets.UTF_8));
        String importReference = portfolioContext.importReference(legacyReference);

        try {
            if (!COMPLETED_STATUS.equalsIgnoreCase(status)) {
                return ParsedOrder.skipped(rowNumber, status, orderDateText, isin,
                        null, null, importReference, "Se omitirá: el estado no es Finalizada");
            }

            if (isin.isBlank()) {
                throw new IllegalArgumentException("La fila no contiene un ISIN");
            }
            LocalDateTime orderDateTime = parseOrderDate(orderDateText);
            BigDecimal estimatedAmount = parseEstimatedEur(value(values, columns, "importe estimado"));
            BigDecimal quantity = parseNumber(value(values, columns, "nº de participaciones"));
            if (estimatedAmount.signum() <= 0 || quantity.signum() <= 0) {
                throw new IllegalArgumentException("Amount and units must be greater than zero");
            }
            estimatedAmount = estimatedAmount.setScale(2, RoundingMode.HALF_UP);
        } catch (RuntimeException exception) {
            return ParsedOrder.skipped(rowNumber,
                    status,
                    orderDateText,
                    isin,
                    null,
                    null,
                    importReference,
                    exception.getMessage());
        }

        LocalDateTime orderDateTime = parseOrderDate(orderDateText);
        BigDecimal estimatedAmount = parseEstimatedEur(value(values, columns, "importe estimado"))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal quantity = parseNumber(value(values, columns, "nº de participaciones"));
        Asset asset = assetRepository
                .findByIdentifierIgnoreCaseAndPlatformIgnoreCaseAndPortfolioId(isin, PLATFORM, portfolioContext.id())
                .orElse(null);
        boolean alreadyImported = transactionRepository.existsByImportReferenceInAndAssetPortfolioId(
                List.of(importReference, legacyReference), portfolioContext.id());
        String message = null;
        if (alreadyImported) {
            message = "Esta fila ya se había importado";
        } else if (asset == null) {
            message = "No hay un activo de MyInvestor asociado a este ISIN; crea el activo antes de importar";
        } else if (!"EUR".equalsIgnoreCase(asset.getCurrency())) {
            message = "La divisa del activo asociado no es EUR";
        }
        return new ParsedOrder(rowNumber, status, orderDateTime.toLocalDate(), orderDateTime.toLocalTime(),
                orderDateText, isin, estimatedAmount, quantity, asset, importReference,
                message == null, alreadyImported, message);
    }

    private LocalDateTime parseOrderDate(String value) {
        try {
            if (value.length() == 10) {
                LocalDate date = LocalDate.parse(value, DATE_FORMAT);
                return date.atStartOfDay();
            }
            return LocalDateTime.parse(value, DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm:ss"));
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Order date must use dd/MM/yyyy, optionally with HH:mm:ss");
        }
    }

    private BigDecimal parseEstimatedEur(String rawValue) {
        Matcher currencyMatcher = CURRENCY_CODE.matcher(rawValue);
        if (!currencyMatcher.find() || !"EUR".equalsIgnoreCase(currencyMatcher.group(1))) {
            throw new IllegalArgumentException("Estimated amount must specify EUR");
        }
        return parseNumber(rawValue.replaceAll("(?i)EUR|€", ""));
    }

    private BigDecimal parseNumber(String rawValue) {
        String normalized = rawValue.replace('\u00A0', ' ').trim().replace(" ", "");
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Numeric value is empty");
        }
        int comma = normalized.lastIndexOf(',');
        int dot = normalized.lastIndexOf('.');
        if (comma >= 0 && dot >= 0) {
            char decimalSeparator = comma > dot ? ',' : '.';
            char groupingSeparator = decimalSeparator == ',' ? '.' : ',';
            normalized = normalized.replace(String.valueOf(groupingSeparator), "");
            if (decimalSeparator == ',') {
                normalized = normalized.replace(',', '.');
            }
        } else if (comma >= 0) {
            normalized = normalized.replace(',', '.');
        }
        if (!normalized.matches("[+-]?\\d+(\\.\\d+)?")) {
            throw new IllegalArgumentException("Numeric value has an unsupported format");
        }
        return new BigDecimal(normalized);
    }

    private List<List<String>> parseSemicolonCsv(String content) {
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
            } else if (current == ';') {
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
            throw badRequest("CSV contains an unterminated quoted field");
        }
        if (field.length() > 0 || !record.isEmpty()) {
            record.add(field.toString());
            records.add(record);
        }
        return records;
    }

    private String value(List<String> values, Map<String, Integer> columns, String name) {
        int index = columns.get(name);
        if (index >= values.size()) {
            throw new IllegalArgumentException("CSV row is missing the " + name + " value");
        }
        return values.get(index).trim();
    }

    private String safeValue(List<String> values, Map<String, Integer> columns, String name) {
        Integer index = columns.get(name);
        return index != null && index < values.size() ? values.get(index).trim() : "";
    }

    private MyInvestorOrderPreviewRow toPreviewRow(ParsedOrder order) {
        return new MyInvestorOrderPreviewRow(
                order.rowNumber(),
                order.status(),
                order.date() == null ? order.orderDateText() : order.date().toString(),
                order.isin(),
                order.estimatedAmount() == null ? null : order.estimatedAmount().toPlainString(),
                order.quantity() == null ? null : order.quantity().toPlainString(),
                order.asset() == null ? null : order.asset().getId(),
                order.asset() == null ? null : order.asset().getName(),
                order.importable(),
                order.alreadyImported(),
                order.message()
        );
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

    private record ParsedFile(List<ParsedOrder> rows) {
    }

    private record ParsedOrder(
            int rowNumber,
            String status,
            LocalDate date,
            LocalTime time,
            String orderDateText,
            String isin,
            BigDecimal estimatedAmount,
            BigDecimal quantity,
            Asset asset,
            String importReference,
            boolean importable,
            boolean alreadyImported,
            String message
    ) {
        static ParsedOrder skipped(int rowNumber, String status, String orderDateText, String isin,
                                   BigDecimal estimatedAmount, BigDecimal quantity,
                                   String importReference, String message) {
            return new ParsedOrder(rowNumber, status, null, null, orderDateText, isin,
                    estimatedAmount, quantity, null, importReference, false, false, message);
        }
    }
}
