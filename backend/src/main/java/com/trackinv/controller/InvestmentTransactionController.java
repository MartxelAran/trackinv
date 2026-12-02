package com.trackinv.controller;

import com.trackinv.dto.TransactionRequest;
import com.trackinv.dto.TransactionPreviewResponse;
import com.trackinv.dto.TransactionResponse;
import com.trackinv.dto.TransactionEditDetails;
import com.trackinv.dto.TransactionEditPreview;
import com.trackinv.service.InvestmentTransactionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/transactions")
public class InvestmentTransactionController {

    private final InvestmentTransactionService transactionService;

    public InvestmentTransactionController(InvestmentTransactionService transactionService) {
        this.transactionService = transactionService;
    }

    @GetMapping
    public List<TransactionResponse> findAll() {
        return transactionService.findAll();
    }

    @GetMapping("/asset/{assetId}")
    public List<TransactionResponse> findByAssetId(@PathVariable Long assetId) {
        return transactionService.findByAssetId(assetId);
    }

    @GetMapping("/{id}")
    public TransactionResponse findById(@PathVariable Long id) {
        return transactionService.findById(id);
    }

    @PostMapping
    public ResponseEntity<TransactionResponse> create(@Valid @RequestBody TransactionRequest request) {
        TransactionResponse created = transactionService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PostMapping("/preview")
    public TransactionPreviewResponse preview(@Valid @RequestBody TransactionRequest request) {
        return TransactionPreviewResponse.from(transactionService.preview(request));
    }

    @PutMapping("/{id}")
    public TransactionResponse update(@PathVariable Long id,
                                      @Valid @RequestBody TransactionRequest request) {
        return transactionService.update(id, request);
    }

    @GetMapping("/{id}/details")
    public TransactionEditDetails details(@PathVariable Long id) { return transactionService.editDetails(id); }

    @PostMapping("/{id}/preview")
    public TransactionEditPreview previewUpdate(@PathVariable Long id, @Valid @RequestBody TransactionRequest request) {
        return transactionService.previewUpdate(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        transactionService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
