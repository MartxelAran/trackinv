package com.trackinv.controller;

import com.trackinv.dto.PortfolioRequest;
import com.trackinv.dto.PortfolioResponse;
import com.trackinv.service.PortfolioService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/portfolios")
public class PortfolioController {
    private final PortfolioService portfolios;
    public PortfolioController(PortfolioService portfolios) { this.portfolios = portfolios; }
    @GetMapping public List<PortfolioResponse> list() { return portfolios.list(); }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public PortfolioResponse create(@Valid @RequestBody PortfolioRequest request) { return portfolios.create(request); }
    @PutMapping("/{id}")
    public PortfolioResponse update(@PathVariable Long id, @Valid @RequestBody PortfolioRequest request) { return portfolios.update(id, request); }
}
