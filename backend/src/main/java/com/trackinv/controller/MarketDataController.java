package com.trackinv.controller;

import com.trackinv.dto.MarketHistoryResponse;
import com.trackinv.service.MarketDataService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/market-data/assets")
public class MarketDataController {

    private final MarketDataService marketDataService;

    public MarketDataController(MarketDataService marketDataService) {
        this.marketDataService = marketDataService;
    }

    @GetMapping("/{assetId}/history")
    public MarketHistoryResponse getHistory(@PathVariable Long assetId,
                                            @RequestParam(defaultValue = "EUR") String currency) {
        return marketDataService.getHistory(assetId, currency);
    }
}
