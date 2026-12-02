package com.trackinv.service;

import com.trackinv.dto.PortfolioRequest;
import com.trackinv.dto.PortfolioResponse;
import com.trackinv.model.Portfolio;
import com.trackinv.repository.PortfolioRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@Service
public class PortfolioService {
    private final PortfolioRepository portfolios;
    private final CurrentUserService users;
    public PortfolioService(PortfolioRepository portfolios, CurrentUserService users) { this.portfolios = portfolios; this.users = users; }

    @Transactional(readOnly = true)
    public List<PortfolioResponse> list() {
        return portfolios.findByOwnerIdOrderByCreatedAtAscIdAsc(users.require().getId()).stream().map(PortfolioResponse::from).toList();
    }

    @Transactional
    public PortfolioResponse create(PortfolioRequest request) {
        Portfolio portfolio = new Portfolio(); portfolio.setOwner(users.require());
        apply(portfolio, request);
        return PortfolioResponse.from(portfolios.save(portfolio));
    }

    @Transactional
    public PortfolioResponse update(Long id, PortfolioRequest request) {
        Portfolio portfolio = portfolios.findByIdAndOwnerId(id, users.require().getId()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Cartera no encontrada."));
        apply(portfolio, request);
        return PortfolioResponse.from(portfolios.save(portfolio));
    }

    private void apply(Portfolio portfolio, PortfolioRequest request) {
        portfolio.setName(request.name().trim());
        portfolio.setDescription(request.description() == null ? null : request.description().trim());
    }
}
