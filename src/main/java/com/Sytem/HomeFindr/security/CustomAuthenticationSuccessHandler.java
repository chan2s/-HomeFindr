package com.Sytem.HomeFindr.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collection;

@Component
public class CustomAuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication) throws IOException, ServletException {

        Collection<? extends GrantedAuthority> authorities = authentication.getAuthorities();

        String redirectUrl = determineTargetUrl(authorities);

        System.out.println("=== AUTHENTICATION SUCCESS ===");
        System.out.println("Username: " + authentication.getName());
        System.out.println("Authorities: " + authorities);
        System.out.println("Redirecting to: " + redirectUrl);
        System.out.println("==============================");

        response.sendRedirect(redirectUrl);
    }

    private String determineTargetUrl(Collection<? extends GrantedAuthority> authorities) {
        // Check roles in order of priority
        if (hasAuthority(authorities, "ROLE_ADMIN")) {
            return "/admin/dashboard";
        } else if (hasAuthority(authorities, "ROLE_OWNER")) {
            return "/owner/dashboard";
        } else if (hasAuthority(authorities, "ROLE_PENDING_OWNER")) {
            return "/pending/dashboard";
        } else if (hasAuthority(authorities, "ROLE_GUEST")) {
            return "/guest/dashboard";
        } else {
            // Default fallback - redirect to landing page
            System.out.println("⚠️ No specific role found, redirecting to landing page");
            return "/";
        }
    }

    private boolean hasAuthority(Collection<? extends GrantedAuthority> authorities, String role) {
        return authorities.stream().anyMatch(a -> a.getAuthority().equals(role));
    }
}