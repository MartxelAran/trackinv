package com.trackinv.service;

import com.trackinv.dto.SetupRequest;
import com.trackinv.model.AppUser;
import com.trackinv.model.Portfolio;
import com.trackinv.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountSetupServiceTest {
    @Mock AppUserRepository users;
    @Mock PortfolioRepository portfolios;
    @Mock AssetRepository assets;
    @Mock PasswordEncoder passwords;
    @Mock EntityManager entityManager;
    @Mock Query lock;
    private AccountSetupService service;
    private static final String TOKEN = "test-setup-secret-at-least-24-characters";

    @BeforeEach void setUp() { service = new AccountSetupService(users, portfolios, assets, passwords, entityManager, TOKEN); }

    @Test void refusesWrongTokenBeforeAnyDataChange() {
        assertThatThrownBy(() -> service.setup(request("wrong", true))).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(users, portfolios, assets, passwords, entityManager);
    }

    @Test void requiresExplicitLegacyOwnershipConfirmation() {
        assertThatThrownBy(() -> service.setup(request(TOKEN, false))).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(users, portfolios, assets, passwords, entityManager);
    }

    @Test void initialSetupIsLockedAfterFirstAccount() {
        when(entityManager.createNativeQuery(anyString())).thenReturn(lock);
        when(users.count()).thenReturn(1L);
        assertThatThrownBy(() -> service.setup(request(TOKEN, true))).isInstanceOf(ResponseStatusException.class);
        verify(users, never()).saveAndFlush(any()); verifyNoInteractions(portfolios, assets, passwords);
    }

    @Test void createsHashedAccountAndAssignsLegacyAssetsWithoutChangingTransactions() {
        when(entityManager.createNativeQuery(anyString())).thenReturn(lock);
        when(passwords.encode("long-test-password")).thenReturn("encoded-password-hash");
        when(users.saveAndFlush(any())).thenAnswer(invocation -> {
            AppUser user = invocation.getArgument(0); ReflectionTestUtils.setField(user, "id", 7L); return user;
        });
        var result = service.setup(request(TOKEN, true));
        assertThat(result.email()).isEqualTo("owner@example.test");
        verify(users).saveAndFlush(argThat(user -> user.getPasswordHash().equals("encoded-password-hash")));
        verify(assets).assignLegacyAssets(argThat(portfolio -> portfolio.getName().equals("Mi cartera actual")
                && portfolio.getOwner().getId().equals(7L)));
    }

    private SetupRequest request(String token, boolean claim) {
        return new SetupRequest(token, "OWNER@example.test", "Owner", "long-test-password", claim);
    }
}
