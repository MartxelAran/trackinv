package com.trackinv.controller;

import com.trackinv.dto.*;
import com.trackinv.service.PortfolioPlanningService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/portfolio/plan")
public class PortfolioPlanningController {
    private final PortfolioPlanningService planning;
    public PortfolioPlanningController(PortfolioPlanningService planning) { this.planning = planning; }
    @GetMapping public PortfolioPlanResponse get() { return planning.getPlan(); }
    @PutMapping("/goal") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void goal(@Valid @RequestBody PortfolioGoalRequest request) { planning.saveGoal(request); }
    @PutMapping("/allocation") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void allocation(@Valid @RequestBody AllocationRequest request) { planning.saveAllocation(request); }
}
