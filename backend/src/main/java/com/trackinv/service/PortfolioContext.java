package com.trackinv.service;

import com.trackinv.model.Portfolio;
import com.trackinv.repository.PortfolioRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Component
@RequestScope
public class PortfolioContext {
    private final HttpServletRequest request;
    private final CurrentUserService users;
    private final PortfolioRepository portfolios;
    private Portfolio selected;

    public PortfolioContext(HttpServletRequest request, CurrentUserService users, PortfolioRepository portfolios) {
        this.request = request; this.users = users; this.portfolios = portfolios;
    }

    public Portfolio portfolio() {
        if (selected == null) {
            long id;
            try {
                id = Long.parseLong(request.getHeader("X-Portfolio-Id"));
                if (id <= 0) throw new NumberFormatException();
            } catch (NumberFormatException exception) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona una cartera para continuar.");
            }
            selected = portfolios.findByIdAndOwnerId(id, users.require().getId()).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Cartera no encontrada."));
        }
        return selected;
    }

    public Long id() { return portfolio().getId(); }

    public String importReference(String sourceReference) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest((id() + ":" + sourceReference).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) { throw new IllegalStateException(exception); }
    }
}
