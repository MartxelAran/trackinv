package com.trackinv.config;

import com.trackinv.repository.AppUserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import java.util.Locale;
import com.trackinv.controller.WebAppController;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import com.trackinv.service.AuthThrottleService;
import com.trackinv.service.AuthSessionPolicy;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CsrfFilter;
import java.time.Clock;

@Configuration
public class SecurityConfig {
    @Bean public PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(12); }
    @Bean public Clock securityClock() { return Clock.systemUTC(); }

    @Bean
    public UserDetailsService userDetailsService(AppUserRepository users) {
        return email -> users.findByEmail(email.trim().toLowerCase(Locale.ROOT))
                .map(user -> User.withUsername(user.getEmail()).password(user.getPasswordHash()).disabled(!user.isEmailVerified()).roles("USER").build())
                .orElseThrow(() -> new UsernameNotFoundException("Credenciales no válidas"));
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
            @Value("${server.servlet.session.cookie.secure:false}") boolean secureCookies,
            AuthThrottleService throttle,AuthSessionPolicy sessions,com.trackinv.service.LoginFlowService loginFlow, AppUserRepository users) throws Exception {
        var csrfCookies = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfCookies.setCookieCustomizer(cookie -> cookie.secure(secureCookies).sameSite("Lax"));
        http.authorizeHttpRequests(auth -> auth
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers(request -> request.getDispatcherType() == DispatcherType.FORWARD
                        && "/index.html".equals(request.getServletPath())).permitAll()
                .requestMatchers("/api/auth/status", "/api/auth/csrf", "/api/auth/setup", "/api/auth/login", "/api/auth/register", "/api/auth/verify-email", "/api/auth/resend-verification", "/api/auth/mfa/challenge").permitAll()
                .requestMatchers(HttpMethod.GET, WebAppController.ROUTES).permitAll()
                .requestMatchers(HttpMethod.HEAD, WebAppController.ROUTES).permitAll()
                .requestMatchers(HttpMethod.GET, WebAppController.ASSET_DETAIL_ROUTE).permitAll()
                .requestMatchers(HttpMethod.HEAD, WebAppController.ASSET_DETAIL_ROUTE).permitAll()
                .requestMatchers(HttpMethod.GET, "/index.html", "/assets/**", "/brand/**", "/favicon.ico", "/favicon.svg", "/api/health").permitAll()
                .requestMatchers(HttpMethod.HEAD, "/index.html", "/assets/**", "/brand/**", "/favicon.ico", "/favicon.svg", "/api/health").permitAll()
                .anyRequest().authenticated())
            .csrf(csrf -> csrf.csrfTokenRepository(csrfCookies)
                    .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
            .requestCache(cache -> cache.disable())
            .addFilterAfter(new AuthSessionFilter(sessions,secureCookies,users),SecurityContextHolderFilter.class)
            .addFilterAfter(new AuthAttemptFilter(throttle),CsrfFilter.class)
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint((request, response, exception) -> {
                    response.setStatus(401); response.setContentType("application/problem+json;charset=UTF-8");
                    response.getWriter().write("{\"status\":401,\"detail\":\"Inicia sesión para continuar.\"}");
                })
                .accessDeniedHandler((request, response, exception) -> {
                    response.setStatus(403); response.setContentType("application/problem+json;charset=UTF-8");
                    response.getWriter().write("{\"status\":403,\"detail\":\"La solicitud no es válida. Recarga la página y vuelve a intentarlo.\"}");
                }))
            .formLogin(login -> login.loginPage("/login").loginProcessingUrl("/api/auth/login")
                .successHandler((request, response, authentication) -> {
                    try { loginFlow.passwordAccepted(request,response,authentication); }
                    catch(org.springframework.dao.DataAccessException|org.springframework.transaction.TransactionException exception) {
                        request.getSession().invalidate(); org.springframework.security.core.context.SecurityContextHolder.clearContext();
                        AuthAttemptFilter.problem(response,503,"No se puede completar el acceso en este momento. Inténtalo más tarde.");
                    }
                })
                .failureHandler((request, response, exception) -> {
                    response.setStatus(401); response.setContentType("application/problem+json;charset=UTF-8");
                    response.getWriter().write("{\"status\":401,\"detail\":\"Email o contraseña incorrectos.\"}");
                }).permitAll())
            .logout(logout -> logout.logoutUrl("/api/auth/logout")
                .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204))
                .deleteCookies("JSESSIONID"));
        return http.build();
    }
}
