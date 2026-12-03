package com.trackinv.controller;
import com.trackinv.dto.*;
import com.trackinv.service.WatchlistService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;
@RestController @RequestMapping("/api/watchlist")
public class WatchlistController {
    private final WatchlistService service;
    public WatchlistController(WatchlistService service) { this.service=service; }
    @GetMapping public List<WatchlistResponse> list() { return service.list(); }
    @PostMapping @ResponseStatus(HttpStatus.CREATED) public WatchlistResponse create(@Valid @RequestBody WatchlistRequest input) { return service.create(input); }
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(@PathVariable Long id) { service.delete(id); }
    @PostMapping("/{id}/history") public MarketHistoryResponse history(@PathVariable Long id) { return service.history(id); }
}
