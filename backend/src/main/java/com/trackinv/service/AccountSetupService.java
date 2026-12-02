package com.trackinv.service;

import com.trackinv.dto.SetupRequest;
import com.trackinv.dto.UserResponse;
import com.trackinv.model.AppUser;
import com.trackinv.model.Portfolio;
import com.trackinv.repository.AppUserRepository;
import com.trackinv.repository.AssetRepository;
import com.trackinv.repository.PortfolioRepository;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

@Service
public class AccountSetupService {
    private final AppUserRepository users;
    private final PortfolioRepository portfolios;
    private final AssetRepository assets;
    private final PasswordEncoder passwords;
    private final EntityManager entityManager;
    private final String setupToken;

    public AccountSetupService(AppUserRepository users, PortfolioRepository portfolios, AssetRepository assets,
            PasswordEncoder passwords, EntityManager entityManager, @Value("${trackinv.setup-token:}") String setupToken) {
        this.users = users; this.portfolios = portfolios; this.assets = assets;
        this.passwords = passwords; this.entityManager = entityManager; this.setupToken = setupToken;
    }

    public boolean initialized() { return users.count() > 0; }
    public boolean configured() { return setupToken.length() >= 24 && !setupToken.startsWith("replace-"); }

    @Transactional
    public UserResponse setup(SetupRequest request) {
        if (!configured() || !MessageDigest.isEqual(setupToken.getBytes(StandardCharsets.UTF_8),
                request.setupToken().getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Clave de configuración no válida.");
        }
        if (!request.claimExistingData() || request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Confirma la propiedad de los datos y utiliza una contraseña de hasta 72 bytes.");
        }
        // Serialize initial setup across processes; the transaction owns this PostgreSQL lock until commit.
        entityManager.createNativeQuery("select pg_advisory_xact_lock(724893121)").getSingleResult();
        if (initialized()) throw new ResponseStatusException(HttpStatus.CONFLICT, "La cuenta inicial ya está configurada.");
        AppUser user = new AppUser();
        user.setEmail(request.email().trim().toLowerCase(Locale.ROOT));
        user.setDisplayName(request.displayName().trim());
        user.setPasswordHash(passwords.encode(request.password()));
        users.saveAndFlush(user);
        Portfolio portfolio = new Portfolio();
        portfolio.setOwner(user); portfolio.setName("Mi cartera actual");
        portfolio.setDescription("Inversiones registradas antes de configurar la cuenta.");
        portfolios.saveAndFlush(portfolio);
        assets.assignLegacyAssets(portfolio);
        return UserResponse.from(user);
    }
}
