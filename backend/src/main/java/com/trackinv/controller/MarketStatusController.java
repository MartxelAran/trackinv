package com.trackinv.controller;

import com.trackinv.dto.MarketStatusResponse;
import com.trackinv.service.MarketStatusService;
import com.trackinv.service.MarketDataService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController @RequestMapping("/api/market-data/status")
public class MarketStatusController {
    private final MarketStatusService status;
    private final MarketDataService market;
    public MarketStatusController(MarketStatusService status, MarketDataService market) { this.status = status; this.market = market; }
    @GetMapping public List<MarketStatusResponse> list() { return status.list(); }
    @PostMapping("/{assetId}/check") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void check(@PathVariable Long assetId) { market.checkAssetReference(assetId); }
}
