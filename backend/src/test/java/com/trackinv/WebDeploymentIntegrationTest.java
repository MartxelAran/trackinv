package com.trackinv;

import com.trackinv.controller.WebAppController;
import jakarta.servlet.DispatcherType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties="server.servlet.session.cookie.secure=true") @AutoConfigureMockMvc @Transactional
class WebDeploymentIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired com.trackinv.repository.AppUserRepository users;
    private String email;
    @org.junit.jupiter.api.BeforeEach void createUser() {
        email = "deployment-" + java.util.UUID.randomUUID() + "@example.test";
        var user = new com.trackinv.model.AppUser(); user.setEmail(email); user.setDisplayName("Test"); user.setPasswordHash("not-a-login-hash"); users.saveAndFlush(user);
    }

    @Test void publicFrontendCanLoadBeforeLoginAndRefreshEveryReactRoute() throws Exception {
        for(String route:WebAppController.ROUTES) {
            mvc.perform(get(route)).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
            mvc.perform(head(route)).andExpect(status().isOk());
        }
        mvc.perform(get("/portfolio/42")).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        mvc.perform(head("/portfolio/42")).andExpect(status().isOk());
        mvc.perform(get("/index.html")).andExpect(status().isOk()).andExpect(content().string(containsString("Trackinv deployment fixture")));
        mvc.perform(get("/brand/deployment-test.svg")).andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("image/svg+xml"));
        mvc.perform(get("/assets/deployment-test.js")).andExpect(status().isOk()).andExpect(header().string("Cache-Control",containsString("immutable")));
    }
    @Test void frontendForwardDoesNotExposeTheApi() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        for(String path:new String[]{"/api/assets","/api/transactions","/api/portfolio/backup","/api/portfolio/evolution","/api/watchlist","/api/does-not-exist"}) mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/does-not-exist").with(user(email))).andExpect(status().isNotFound());
        mvc.perform(get("/portfolio/missing.js").with(user(email))).andExpect(status().isNotFound());
        mvc.perform(get("/brand/missing.svg")).andExpect(status().isNotFound());
        mvc.perform(get("/assets/missing.js")).andExpect(status().isNotFound());
        mvc.perform(post("/api/assets").with(user(email))).andExpect(status().isForbidden());
        mvc.perform(get("/api/assets").with(request -> { request.setDispatcherType(DispatcherType.FORWARD); return request; })).andExpect(status().isUnauthorized());
    }
    @Test void csrfCookieIsSecureAndSameSiteInTheHttpsConfiguration() throws Exception {
        mvc.perform(get("/api/auth/csrf").secure(true)).andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie",containsString("Secure")))
                .andExpect(result -> org.assertj.core.api.Assertions.assertThat(
                        result.getResponse().getCookie("XSRF-TOKEN").getAttribute("SameSite")).isEqualTo("Lax"));
    }
}
