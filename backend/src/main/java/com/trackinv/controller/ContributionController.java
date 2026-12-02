package com.trackinv.controller;

import com.trackinv.dto.*;
import com.trackinv.service.ContributionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/contributions")
public class ContributionController {
    private final ContributionService service;
    public ContributionController(ContributionService service) { this.service = service; }
    public record ActiveRequest(@NotNull Boolean active) { }
    public record CompleteRequest(@NotNull Long transactionId, Boolean confirmDifference) { }
    @GetMapping public ContributionResponse list(@RequestParam(required = false) String month) { return service.list(month); }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public void create(@Valid @RequestBody ContributionRequest request) { service.create(request); }
    @PatchMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void active(@PathVariable Long id, @Valid @RequestBody ActiveRequest request) { service.setActive(id, request.active()); }
    @PutMapping("/{id}/months/{month}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void complete(@PathVariable Long id, @PathVariable String month, @Valid @RequestBody CompleteRequest request) {
        service.complete(id, month, request.transactionId(), Boolean.TRUE.equals(request.confirmDifference()));
    }
    @DeleteMapping("/{id}/months/{month}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void undo(@PathVariable Long id, @PathVariable String month) { service.undo(id, month); }
}
