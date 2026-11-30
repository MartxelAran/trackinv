package com.trackinv.controller;

import com.trackinv.dto.PortfolioAnalysisResponse;
import com.trackinv.service.PortfolioAnalysisService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/portfolio/analysis")
public class PortfolioAnalysisController {
    private final PortfolioAnalysisService portfolioAnalysisService;

    public PortfolioAnalysisController(PortfolioAnalysisService portfolioAnalysisService) {
        this.portfolioAnalysisService = portfolioAnalysisService;
    }

    @GetMapping
    public PortfolioAnalysisResponse getAnalysis() {
        return portfolioAnalysisService.getAnalysis();
    }
}
