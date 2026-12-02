package com.trackinv.service;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Component
public class InversisFileParser {
    private static final List<String> HEADERS = List.of("FECHAS", "OPERACION", "MERCADO", "OPERACION", "ISIN",
            "VALOR", "TITULOS/NOMINAL", "DIVISA", "PRECIO NETO", "IMPORTE NETO", "OPERACION", "LIQUIDACION");
    private static final Set<String> FUND_MARKETS = Set.of("FONDOS EXTRANJEROS", "FONDOS NACIONALES", "FONDOS DE INVERSION");

    public List<Movement> parse(MultipartFile file) {
        if (file == null || file.isEmpty()) throw badRequest("Selecciona la exportación de movimientos de Inversis.");
        if (file.getSize() > 1_048_576) throw badRequest("El archivo no puede superar 1 MB.");
        try {
            // Read the local stream only. jsoup detects the export's declared ISO-8859-1 charset.
            var document = Jsoup.parse(new ByteArrayInputStream(file.getBytes()), null, "");
            var tables = document.select("table").stream().filter(table -> table.select("th").stream()
                    .map(cell -> normalized(cell.text())).toList().equals(HEADERS)).toList();
            if (tables.size() != 1) throw badRequest("No se reconoce la tabla de movimientos de Inversis. Sube el .xls original (HTML), sin convertirlo a Excel binario ni XLSX.");
            List<Movement> rows = new ArrayList<>();
            int rowNumber = 0;
            for (Element row : tables.getFirst().select("tr")) {
                rowNumber++;
                var cells = row.children().stream().filter(cell -> cell.tagName().equals("td")).toList();
                if (cells.isEmpty()) continue;
                if (rows.size() >= 5000) throw badRequest("La exportación supera el límite de 5.000 movimientos.");
                rows.add(parseRow(rowNumber, cells));
            }
            if (rows.isEmpty()) throw badRequest("La exportación no contiene movimientos.");
            return rows;
        } catch (IOException exception) { throw badRequest("No se ha podido leer el archivo de Inversis."); }
    }

    private Movement parseRow(int rowNumber, List<Element> cells) {
        String id = cells.size() > 2 ? cells.get(2).text().trim() : "";
        String operation = cells.size() > 4 ? cells.get(4).text().trim() : "";
        String isin = cells.size() > 5 ? cells.get(5).text().trim().toUpperCase(Locale.ROOT) : "";
        String name = cells.size() > 6 ? cells.get(6).text().trim() : "";
        String currency = cells.size() > 8 ? cells.get(8).text().trim().toUpperCase(Locale.ROOT) : "";
        try {
            if (cells.size() != 11) throw new IllegalArgumentException("Se esperaban 11 columnas en esta fila.");
            LocalDate date = LocalDate.parse(cells.get(0).text().trim());
            LocalDate settlement = LocalDate.parse(cells.get(1).text().trim());
            if (!id.matches("[A-Za-z0-9._/-]{1,80}")) throw new IllegalArgumentException("Identificador de operación vacío o no válido.");
            if (!normalized(operation).equals("SUSCRIPCION") || !FUND_MARKETS.contains(normalized(cells.get(3).text()))) {
                return new Movement(rowNumber, id, operation, date, settlement, isin, name, currency,
                        null, null, null, null, "Solo se admiten suscripciones de fondos; este movimiento se omitirá.", true);
            }
            if (!isin.matches("[A-Z]{2}[A-Z0-9]{9}[0-9]")) throw new IllegalArgumentException("ISIN no válido.");
            if (name.isBlank() || name.length() > 255) throw new IllegalArgumentException("Nombre de fondo vacío o demasiado largo.");
            if (!currency.matches("[A-Z]{3}")) throw new IllegalArgumentException("Divisa no válida.");
            BigDecimal quantity = number(cells.get(7), 12, 8, "participaciones");
            BigDecimal price = number(cells.get(9), 12, 8, "precio neto");
            BigDecimal amount = number(cells.get(10), 18, 2, "importe neto").setScale(2, RoundingMode.HALF_UP);
            BigDecimal calculated = quantity.multiply(price).setScale(2, RoundingMode.HALF_UP);
            String warning = calculated.compareTo(amount) == 0 ? null
                    : "El producto de unidades y precio difiere del neto comunicado; se conservará el importe del archivo sin inferir gastos.";
            return new Movement(rowNumber, id, operation, date, settlement, isin, name, currency, quantity, price, amount, warning, null, false);
        } catch (IllegalArgumentException | java.time.DateTimeException exception) {
            return new Movement(rowNumber, id, operation, null, null, isin, name, currency,
                    null, null, null, null, exception.getMessage(), false);
        }
    }

    private BigDecimal number(Element cell, int integerDigits, int fractionDigits, String label) {
        String numeric = cell.attr("x:num").trim();
        if (!numeric.matches("[+-]?[0-9]+(\\.[0-9]+)?")) {
            throw new IllegalArgumentException("No se reconoce el valor numérico original de " + label + " (x:num).");
        }
        BigDecimal value = new BigDecimal(numeric);
        BigDecimal significant = value.stripTrailingZeros();
        if (value.signum() <= 0 || Math.max(significant.scale(), 0) > fractionDigits
                || significant.precision() - significant.scale() > integerDigits) {
            throw new IllegalArgumentException("Valor de " + label + " fuera de la precisión admitida o no positivo.");
        }
        return value.setScale(Math.min(value.scale(), fractionDigits), RoundingMode.UNNECESSARY);
    }

    private String normalized(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT).replace('\u00a0', ' ').trim().replaceAll("\\s+", " ").replaceAll("\\s*/\\s*", "/");
    }

    private ResponseStatusException badRequest(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }

    public record Movement(int rowNumber, String operationId, String operation, LocalDate date, LocalDate settlementDate,
                           String isin, String name, String currency, BigDecimal quantity, BigDecimal unitPrice,
                           BigDecimal totalAmount, String warning, String error, boolean unsupported) {
        public BigDecimal calculatedAmount() {
            return quantity == null || unitPrice == null ? null : quantity.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
        }
        public BigDecimal difference() {
            return totalAmount == null || calculatedAmount() == null ? null : totalAmount.subtract(calculatedAmount());
        }
    }
}
