package com.trackinv.config;
import com.trackinv.service.AuthSessionPolicy;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

public class AuthSessionFilter extends OncePerRequestFilter {
    private final AuthSessionPolicy policy;
    private final boolean secure;
    private final com.trackinv.repository.AppUserRepository users;
    public AuthSessionFilter(AuthSessionPolicy policy,boolean secure,com.trackinv.repository.AppUserRepository users) { this.policy=policy; this.secure=secure; this.users=users; }
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
        var session=request.getSession(false);
        // Public HTML/assets still load after expiry, while protected API requests must authenticate again.
        var authentication=SecurityContextHolder.getContext().getAuthentication();
        boolean invalid=false;
        if(session!=null&&authentication!=null) {
            Object version=session.getAttribute(com.trackinv.service.LoginFlowService.VERSION);
            long actual=version instanceof Long number?number:0;
            invalid=policy.expired(session)||session.getAttribute(com.trackinv.service.LoginFlowService.PENDING)!=null
                    ||users.findByEmail(authentication.getName()).map(user->!user.isEmailVerified()||user.getSecurityVersion()!=actual).orElse(true);
        }
        if(invalid) {
            session.invalidate(); SecurityContextHolder.clearContext();
            var cookie=new Cookie("JSESSIONID",""); cookie.setPath("/"); cookie.setMaxAge(0); cookie.setSecure(secure); cookie.setHttpOnly(true); cookie.setAttribute("SameSite","Lax"); response.addCookie(cookie);
        }
        chain.doFilter(request,response);
    }
}
