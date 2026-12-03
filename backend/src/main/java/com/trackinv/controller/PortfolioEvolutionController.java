package com.trackinv.controller;
import com.trackinv.dto.PortfolioEvolutionResponse;
import com.trackinv.service.PortfolioEvolutionService;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
@RestController @RequestMapping("/api/portfolio/evolution")
public class PortfolioEvolutionController {
    private final PortfolioEvolutionService service;
    public PortfolioEvolutionController(PortfolioEvolutionService service) { this.service=service; }
    @GetMapping public PortfolioEvolutionResponse get(@RequestParam(required=false) LocalDate from, @RequestParam(required=false) LocalDate to) { return service.evolution(from,to); }
}
