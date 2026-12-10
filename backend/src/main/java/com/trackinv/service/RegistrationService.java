package com.trackinv.service;
import com.trackinv.dto.*;
import com.trackinv.model.*;
import com.trackinv.repository.*;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;

@Service
public class RegistrationService {
    private final AppUserRepository users;
    private final PortfolioRepository portfolios;
    private final PasswordEncoder passwords;
    private final EntityManager entityManager;
    private final boolean enabled;
    private final EmailVerificationService email;
    public RegistrationService(AppUserRepository users,PortfolioRepository portfolios,PasswordEncoder passwords,EntityManager entityManager,
                               @Value("${trackinv.registration.enabled:true}") boolean enabled, EmailVerificationService email) {
        this.users=users; this.portfolios=portfolios; this.passwords=passwords; this.entityManager=entityManager; this.enabled=enabled;
        this.email=email;
    }
    public boolean enabled() { return enabled; }
    @Transactional public UserResponse register(RegistrationRequest input) {
        if(!enabled) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"El registro no está habilitado en esta instalación.");
        if (input.password().getBytes(StandardCharsets.UTF_8).length > 72
                || input.password().codePointCount(0, input.password().length()) < RegistrationRequest.MIN_PASSWORD_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Utiliza al menos %d caracteres y un máximo de 72 bytes UTF-8 para la contraseña."
                            .formatted(RegistrationRequest.MIN_PASSWORD_LENGTH));
        }
        // Same lock as initial setup: a public signup can never become the owner of legacy data.
        entityManager.createNativeQuery("select pg_advisory_xact_lock(724893121)").getSingleResult();
        if(users.count()==0) throw new ResponseStatusException(HttpStatus.CONFLICT,"Primero debe completarse la configuración inicial de la instalación.");
        if(users.findByEmail(input.email()).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT,"No se ha podido crear la cuenta con estos datos. Prueba otro email o inicia sesión.");
        var user=new AppUser(); user.setEmailVerified(false); user.setEmail(input.email()); user.setDisplayName(input.displayName()); user.setPasswordHash(passwords.encode(input.password())); users.saveAndFlush(user);
        email.issue(user);
        var portfolio=new Portfolio(); portfolio.setOwner(user); portfolio.setName("Mi cartera actual"); portfolio.setDescription("Tu primera cartera personal."); portfolios.save(portfolio);
        return UserResponse.from(user);
    }
}
