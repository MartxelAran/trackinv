package com.trackinv.controller;

import com.trackinv.dto.TradeRepublicImportPreview;
import com.trackinv.dto.TradeRepublicImportResult;
import com.trackinv.service.TradeRepublicImportService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping({"/api/imports/trade-republic/purchases", "/api/imports/trade-republic/btc-gold"})
public class TradeRepublicImportController {

    private final TradeRepublicImportService importService;

    public TradeRepublicImportController(TradeRepublicImportService importService) {
        this.importService = importService;
    }

    @PostMapping(path = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public TradeRepublicImportPreview preview(@RequestParam("file") MultipartFile file) {
        return importService.preview(file);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public TradeRepublicImportResult importPurchases(@RequestParam("file") MultipartFile file) {
        return importService.importPurchases(file);
    }
}
