package com.trackinv.service;

import org.springframework.mock.web.MockMultipartFile;
import java.nio.charset.StandardCharsets;

public final class InversisTestFile {
    static final String ISIN = "IE0000000001";
    static final String HEAD = """
            <html><head><meta http-equiv="Content-Type" content="text/html; charset=iso-8859-1"></head><body><table>
            <tr><th colspan="2">Fechas</th><th rowspan="2">Operación</th><th rowspan="2">Mercado</th>
            <th rowspan="2">Operación</th><th rowspan="2">ISIN</th><th rowspan="2">Valor</th>
            <th rowspan="2">Títulos/NOMINAL</th><th rowspan="2">Divisa</th><th rowspan="2">Precio Neto</th><th rowspan="2">Importe neto</th></tr>
            <tr><th>Operación</th><th>Liquidación</th></tr>
            """;

    static String row(String id, String type, String currency, String quantity, String price, String amount) {
        return """
                <tr><td>2026-11-04&nbsp;</td><td>2026-11-06&nbsp;</td><td>%s</td><td>FONDOS EXTRANJEROS</td>
                <td>%s</td><td>%s</td><td>Fondo de prueba</td><td x:num="%s">%s</td><td>%s</td>
                <td x:num="%s">%s</td><td x:num="%s">%s</td></tr>
                """.formatted(id, type, ISIN, quantity, quantity, currency, price, price, amount, amount);
    }

    static MockMultipartFile file(String... rows) {
        return new MockMultipartFile("file", "anonymous.xls", "application/vnd.ms-excel",
                (HEAD + String.join("", rows) + "</table></body></html>").getBytes(StandardCharsets.ISO_8859_1));
    }

    public static MockMultipartFile purchase(String id, String amount) { return file(row(id, "SUSCRIPCION", "EUR", "3.82000000", "13.0660000", amount)); }
}
