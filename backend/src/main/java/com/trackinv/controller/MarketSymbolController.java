package com.trackinv.controller;

import com.trackinv.dto.MarketSymbolResponse;
import com.trackinv.dto.MarketReferenceResponse;
import com.trackinv.service.MarketDataService;
import com.trackinv.service.MarketSymbolSearchService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/market-data/symbols")
public class MarketSymbolController {
    private final MarketSymbolSearchService service;
    private final MarketDataService marketData;

    public MarketSymbolController(MarketSymbolSearchService service, MarketDataService marketData) {
        this.service = service;
        this.marketData = marketData;
    }

    @GetMapping
    public List<MarketSymbolResponse> search(@RequestParam String query) {
        return service.search(query);
    }

    @GetMapping("/check")
    public MarketReferenceResponse check(@RequestParam String symbol,
                                        @RequestParam(defaultValue = "EUR") String currency) {
        return marketData.checkReference(symbol, currency);
    }
}
