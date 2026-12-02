package com.trackinv.service;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.*;
import static com.trackinv.service.InversisTestFile.*;

class InversisFileParserTest {
    private final InversisFileParser parser = new InversisFileParser();

    @Test void parsesOriginalHtmlCharsetDatesAndDecimalAttributes() {
        var rows = parser.parse(purchase("op-1", "49.91"));
        assertThat(rows).hasSize(1);
        var row = rows.getFirst();
        assertThat(row.error()).isNull();
        assertThat(row.date()).hasToString("2026-11-04");
        assertThat(row.settlementDate()).hasToString("2026-11-06");
        assertThat(row.quantity()).isEqualByComparingTo("3.82");
        assertThat(row.unitPrice()).isEqualByComparingTo("13.066");
        assertThat(row.totalAmount()).isEqualByComparingTo("49.91");
    }

    @Test void preservesReportedAmountWhenPriceTimesUnitsDiffers() {
        var row = parser.parse(purchase("op-1", "49.80")).getFirst();
        assertThat(row.totalAmount()).isEqualByComparingTo("49.80");
        assertThat(row.warning()).contains("se conservará");
        assertThat(row.error()).isNull();
    }

    @Test void unsupportedSalesAreExplicitlySkipped() {
        var row = parser.parse(file(row("sell-1", "REEMBOLSO", "EUR", "1", "10", "10"))).getFirst();
        assertThat(row.unsupported()).isTrue();
        assertThat(row.error()).contains("Solo se admiten");
        assertThat(row.quantity()).isNull();
    }

    @Test void rejectsNegativeAmountsAndUnsupportedPrecision() {
        var rows = parser.parse(file(row("bad-1", "SUSCRIPCION", "EUR", "1", "10", "-10"),
                row("bad-2", "SUSCRIPCION", "EUR", "0.123456789", "10", "1.23")));
        assertThat(rows).allMatch(row -> row.error() != null);
    }

    @Test void rejectsOtherSpreadsheetFormatsAndMissingHeaders() {
        assertThatThrownBy(() -> parser.parse(new MockMultipartFile("file", new byte[]{(byte) 0xD0, (byte) 0xCF, 0x11})))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> parser.parse(new MockMultipartFile("file", "<table><tr><td>test</td></tr></table>".getBytes())))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> parser.parse(null)).isInstanceOf(ResponseStatusException.class);
    }

    @Test void validatesTheSuppliedLocalExportWithoutPersistingItsContents() throws Exception {
        Path sample = Path.of("..", "salida.xls");
        Assumptions.assumeTrue(Files.exists(sample), "Private local export is not part of the repository");
        var rows = parser.parse(new MockMultipartFile("file", "salida.xls", "application/vnd.ms-excel", Files.readAllBytes(sample)));
        assertThat(rows).hasSize(55);
        assertThat(rows.stream().filter(row -> row.error() != null).count()).isZero();
    }
}
