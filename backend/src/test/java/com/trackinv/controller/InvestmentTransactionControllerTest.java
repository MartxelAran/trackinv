package com.trackinv.controller;

import com.trackinv.dto.TransactionResponse;
import com.trackinv.exception.PortfolioApiExceptionHandler;
import com.trackinv.model.TransactionType;
import com.trackinv.service.InvestmentTransactionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class InvestmentTransactionControllerTest {
    private InvestmentTransactionService service;
    private MockMvc mvc;

    private static final String VALID_REQUEST = """
            {"assetId":1,"type":"BUY","date":"2026-01-01","time":"12:00",
             "quantity":"2.5","unitPrice":"10.125","fees":"0.30","taxes":"0.20"}
            """;

    @BeforeEach
    void setUp() {
        service = mock(InvestmentTransactionService.class);
        mvc = MockMvcBuilders.standaloneSetup(new InvestmentTransactionController(service))
                .setControllerAdvice(new PortfolioApiExceptionHandler()).build();
    }

    @Test
    void previewReturnsCalculatedAmountWithoutCreatingTransaction() throws Exception {
        when(service.preview(any())).thenReturn(new TransactionResponse(null, 1L, "Test asset",
                TransactionType.BUY, LocalDate.of(2026, 1, 1), LocalTime.NOON,
                new BigDecimal("2.5"), new BigDecimal("10.125"), new BigDecimal("0.30"),
                new BigDecimal("0.20"), new BigDecimal("25.81"), false, false, null));

        mvc.perform(post("/api/transactions/preview").contentType(MediaType.APPLICATION_JSON).content(VALID_REQUEST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value("25.81"))
                .andExpect(jsonPath("$.assetId").value(1));
        verify(service, never()).create(any());
    }

    @Test
    void previewPreservesCentsForLargeMonetaryValues() throws Exception {
        when(service.preview(any())).thenReturn(new TransactionResponse(null, 1L, "Test asset",
                TransactionType.BUY, LocalDate.of(2026, 1, 1), LocalTime.NOON,
                BigDecimal.ONE, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("999999999999999999.99"), false, false, null));

        mvc.perform(post("/api/transactions/preview").contentType(MediaType.APPLICATION_JSON).content(VALID_REQUEST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value("999999999999999999.99"));
    }

    @Test
    void acceptsTotalSpentWithoutUnits() throws Exception {
        when(service.preview(any())).thenReturn(new TransactionResponse(null, 1L, "Test asset",
                TransactionType.BUY, LocalDate.of(2026, 1, 1), LocalTime.NOON,
                BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ONE, new BigDecimal("2"),
                new BigDecimal("103"), false, false, null));

        mvc.perform(post("/api/transactions/preview").contentType(MediaType.APPLICATION_JSON).content("""
                {"assetId":1,"type":"BUY","date":"2026-01-01","time":"12:00",
                 "amount":"103","unitPrice":"10","fees":"1","taxes":"2"}
                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value("10"))
                .andExpect(jsonPath("$.totalAmount").value("103"));
        verify(service).preview(argThat(request -> request.quantity() == null
                && request.amount().compareTo(new BigDecimal("103")) == 0));
    }

    @Test
    void zeroQuantityIsRejectedBeforeService() throws Exception {
        mvc.perform(post("/api/transactions/preview").contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST.replace("\"2.5\"", "\"0\"")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("quantity"));
        verifyNoInteractions(service);
    }

    @Test
    void oversellingReturnsBusinessErrorDetail() throws Exception {
        when(service.preview(any())).thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "A sale cannot exceed the available position at 2026-01-01 12:00"));

        mvc.perform(post("/api/transactions/preview").contentType(MediaType.APPLICATION_JSON).content(VALID_REQUEST))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("A sale cannot exceed the available position at 2026-01-01 12:00"));
    }

    @Test
    void missingAssetReturnsNotFoundWithDetail() throws Exception {
        when(service.preview(any())).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Asset not found"));

        mvc.perform(post("/api/transactions/preview").contentType(MediaType.APPLICATION_JSON).content(VALID_REQUEST))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Asset not found"));
    }

    @Test
    void confirmationAlsoValidatesInput() throws Exception {
        mvc.perform(post("/api/transactions").contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST.replace("\"2.5\"", "\"-1\"")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
