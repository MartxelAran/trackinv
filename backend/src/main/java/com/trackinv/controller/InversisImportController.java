package com.trackinv.controller;

import com.trackinv.dto.InversisImportPreview;
import com.trackinv.dto.InversisImportResult;
import com.trackinv.service.InversisImportService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

@RestController
@RequestMapping("/api/imports/inversis/myinvestor")
public class InversisImportController {
    private final InversisImportService service;
    public InversisImportController(InversisImportService service) { this.service = service; }
    @PostMapping(path = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public InversisImportPreview preview(@RequestParam("file") MultipartFile file) { return service.preview(file); }
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public InversisImportResult importMovements(@RequestParam("file") MultipartFile file,
            @RequestParam(required = false) List<String> confirmedOperationIds,
            @RequestParam(defaultValue = "false") boolean acceptAmountDifferences) {
        return service.importMovements(file, confirmedOperationIds, acceptAmountDifferences);
    }
}
