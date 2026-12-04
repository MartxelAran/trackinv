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
    public AuthSessionFilter(AuthSessionPolicy policy,boolean secure) { this.policy=policy; this.secure=secure; }
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
        var session=request.getSession(false);
        // Public HTML/assets still load after expiry, while protected API requests must authenticate again.
        if(session!=null&&SecurityContextHolder.getContext().getAuthentication()!=null&&policy.expired(session)) {
            session.invalidate(); SecurityContextHolder.clearContext();
            var cookie=new Cookie("JSESSIONID",""); cookie.setPath("/"); cookie.setMaxAge(0); cookie.setSecure(secure); cookie.setHttpOnly(true); cookie.setAttribute("SameSite","Lax"); response.addCookie(cookie);
        }
        chain.doFilter(request,response);
    }
}
