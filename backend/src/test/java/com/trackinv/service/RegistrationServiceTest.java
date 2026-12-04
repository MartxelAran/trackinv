package com.trackinv.service;

import com.trackinv.dto.RegistrationRequest;
import com.trackinv.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class RegistrationServiceTest {
    private final AppUserRepository users = mock(AppUserRepository.class);
    private final PortfolioRepository portfolios = mock(PortfolioRepository.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final EmailVerificationService email = mock(EmailVerificationService.class);
    private final RegistrationRequest request = new RegistrationRequest("new@example.test", "New investor", "a-long-private-password");

    @Test void disabledRegistrationRejectsRequestsBeforeDatabaseOrHashWork() {
        var service = new RegistrationService(users, portfolios, passwords, entityManager, false, email);
        assertThatThrownBy(() -> service.register(request)).isInstanceOfSatisfying(ResponseStatusException.class,
                exception -> org.assertj.core.api.Assertions.assertThat(exception.getStatusCode().value()).isEqualTo(403));
        verifyNoInteractions(users, portfolios, passwords, entityManager);
    }

    @Test void publicRegistrationCannotReplaceInitialOwnerSetup() {
        when(entityManager.createNativeQuery(anyString())).thenReturn(mock(Query.class));
        when(users.count()).thenReturn(0L);
        var service = new RegistrationService(users, portfolios, passwords, entityManager, true, email);
        assertThatThrownBy(() -> service.register(request)).isInstanceOfSatisfying(ResponseStatusException.class,
                exception -> org.assertj.core.api.Assertions.assertThat(exception.getStatusCode().value()).isEqualTo(409));
        verify(users, never()).saveAndFlush(any());
        verifyNoInteractions(portfolios, passwords);
    }
}
