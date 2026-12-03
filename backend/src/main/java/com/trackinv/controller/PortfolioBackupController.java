package com.trackinv.controller;
import com.trackinv.dto.PortfolioBackup;
import com.trackinv.service.PortfolioBackupService;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.nio.charset.StandardCharsets;
@RestController @RequestMapping("/api/portfolio/backup")
public class PortfolioBackupController {
    private final PortfolioBackupService service;
    public PortfolioBackupController(PortfolioBackupService service) { this.service=service; }
    @GetMapping public ResponseEntity<PortfolioBackup> export() { return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=trackinv-cartera.json").body(service.export()); }
    @GetMapping("/{kind}.csv") public ResponseEntity<byte[]> csv(@PathVariable String kind) { return ResponseEntity.ok().contentType(new MediaType("text","csv",StandardCharsets.UTF_8)).header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=trackinv-"+kind+".csv").body(service.csv(kind).getBytes(StandardCharsets.UTF_8)); }
    @PostMapping(value="/preview",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) public PortfolioBackup.Preview preview(@RequestParam MultipartFile file) { return service.preview(file); }
    @PostMapping(value="/restore",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) public PortfolioBackup.Restored restore(@RequestParam MultipartFile file,@RequestParam String digest) { return service.restore(file,digest); }
}
