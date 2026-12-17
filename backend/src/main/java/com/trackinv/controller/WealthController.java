package com.trackinv.controller;

import com.trackinv.dto.WealthDto;
import com.trackinv.service.WealthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/wealth")
public class WealthController {
    private final WealthService service;

    public WealthController(WealthService service) {
        this.service = service;
    }

    @GetMapping
    public WealthDto.Overview overview() {
        return service.overview();
    }

    @GetMapping("/accounts")
    public List<WealthDto.Account> accounts() {
        return service.accounts();
    }

    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    public WealthDto.Account create(@Valid @RequestBody WealthDto.CreateAccount request) {
        return service.createAccount(request);
    }

    @PutMapping("/balances")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(@Valid @RequestBody WealthDto.BalanceBatch request) {
        service.updateBalances(request);
    }
}
