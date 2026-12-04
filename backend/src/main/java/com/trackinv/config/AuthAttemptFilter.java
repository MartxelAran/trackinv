package com.trackinv.config;

import com.trackinv.service.AuthThrottleService;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.TransactionException;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Instantiated only inside Spring Security's chain, after CSRF and before password authentication. */
public class AuthAttemptFilter extends OncePerRequestFilter {
    private final AuthThrottleService throttle;
    public AuthAttemptFilter(AuthThrottleService throttle) { this.throttle=throttle; }
    private static String path(HttpServletRequest request) { return request.getRequestURI().substring(request.getContextPath().length()); }
    @Override protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getMethod().equals("POST")||!java.util.Set.of("/api/auth/login","/api/auth/register","/api/auth/setup", "/api/auth/verify-email", "/api/auth/resend-verification").contains(path(request));
    }
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
        String action=path(request).substring("/api/auth/".length());
        try {
            long seconds=throttle.reserve(action,request.getRemoteAddr(),action.equals("login")?request.getParameter("username"):null);
            if(seconds>0) {
                response.setHeader("Retry-After",Long.toString(seconds));
                problem(response,429,"Demasiados intentos. Espera "+seconds+" segundos antes de volver a intentarlo."); return;
            }
        } catch(DataAccessException|TransactionException exception) {
            problem(response,503,"No se puede comprobar el acceso en este momento. Inténtalo más tarde."); return;
        }
        if(action.equals("login")) {
            String username=request.getParameter("username"), password=request.getParameter("password");
            if(username==null||username.length()>254||password==null||password.length()>72||password.getBytes(StandardCharsets.UTF_8).length>72) {
                problem(response,401,"Email o contraseña incorrectos."); return;
            }
        }
        chain.doFilter(request,response);
    }
    static void problem(HttpServletResponse response,int status,String detail) throws IOException {
        response.setStatus(status); response.setContentType("application/problem+json;charset=UTF-8");
        response.getWriter().write("{\"status\":"+status+",\"detail\":\""+detail+"\"}");
    }
}
