package com.trackinv.controller;

import com.trackinv.dto.MyInvestorOrderImportResult;
import com.trackinv.dto.MyInvestorOrderPreview;
import com.trackinv.service.MyInvestorOrderImportService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/imports/myinvestor/orders")
public class MyInvestorOrderImportController {

    private final MyInvestorOrderImportService importService;

    public MyInvestorOrderImportController(MyInvestorOrderImportService importService) {
        this.importService = importService;
    }

    @PostMapping(path = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MyInvestorOrderPreview preview(@RequestParam("file") MultipartFile file) {
        return importService.preview(file);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MyInvestorOrderImportResult importOrders(@RequestParam("file") MultipartFile file) {
        return importService.importOrders(file);
    }
}
