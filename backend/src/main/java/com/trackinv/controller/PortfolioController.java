package com.trackinv.controller;

import com.trackinv.dto.PortfolioRequest;
import com.trackinv.dto.PortfolioResponse;
import com.trackinv.service.PortfolioDeletionService;
import com.trackinv.service.PortfolioService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/portfolios")
public class PortfolioController {
    private final PortfolioService portfolios;
    private final PortfolioDeletionService deletion;

    public PortfolioController(PortfolioService portfolios, PortfolioDeletionService deletion) {
        this.portfolios = portfolios;
        this.deletion = deletion;
    }
    @GetMapping public List<PortfolioResponse> list() { return portfolios.list(); }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public PortfolioResponse create(@Valid @RequestBody PortfolioRequest request) { return portfolios.create(request); }
    @PutMapping("/{id}")
    public PortfolioResponse update(@PathVariable Long id, @Valid @RequestBody PortfolioRequest request) { return portfolios.update(id, request); }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) { deletion.delete(id); }
}
