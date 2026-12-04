package com.trackinv.service;

import com.trackinv.model.AppUser;
import com.trackinv.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.server.ResponseStatusException;
import java.time.Clock;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmailVerificationServiceTest {
    @Test void missingSmtpDoesNotGenerateUnusableVerificationLinks() {
        @SuppressWarnings("unchecked") ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        var service = new EmailVerificationService(mock(AppUserRepository.class), provider, Clock.systemUTC(), "http://localhost:5173", "no-reply@example.test");
        var user = new AppUser(); user.setEmail("new@example.test");
        assertThat(service.available()).isFalse();
        assertThatThrownBy(() -> service.issue(user)).isInstanceOfSatisfying(ResponseStatusException.class,
                exception -> assertThat(exception.getStatusCode().value()).isEqualTo(503));
        assertThat(user.getVerificationTokenHash()).isNull();
    }
    @Test void publicVerificationLinksRequireHttpsOutsideLocalhost() {
        @SuppressWarnings("unchecked") ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        assertThatThrownBy(() -> new EmailVerificationService(mock(AppUserRepository.class), provider, Clock.systemUTC(), "http://my-app.example", ""))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
