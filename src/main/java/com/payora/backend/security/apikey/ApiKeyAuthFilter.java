package com.payora.backend.security.apikey;

import java.io.IOException;
import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import com.payora.backend.apikey.ApiKeyCodec;
import com.payora.backend.apikey.ApiKeyService;
import com.payora.backend.apikey.AuthenticatedMerchant;
import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;
import com.payora.backend.security.jwt.JwtAuthFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Authenticates requests to /api/v1/merchant-api/** with "Authorization: Bearer payora_sk_...".
 * Not a @Component: it is added to its own filter chain in SecurityConfig, and registering
 * it as a bean as well would make Spring run it twice.
 */
public class ApiKeyAuthFilter extends OncePerRequestFilter {

    private static final String BEARER = "Bearer ";

    private final ApiKeyService apiKeyService;

    public ApiKeyAuthFilter(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String header = request.getHeader(HttpHeaders.AUTHORIZATION);

        if (header != null && header.startsWith(BEARER)) {
            String key = header.substring(BEARER.length()).trim();
            try {
                if (!ApiKeyCodec.hasValidFormat(key)) {
                    throw new AppException(ErrorCode.INVALID_API_KEY);   // rejected without a database call
                }
                AuthenticatedMerchant merchant = apiKeyService.authenticate(key);

                var authentication = new UsernamePasswordAuthenticationToken(
                        merchant, null, List.of(new SimpleGrantedAuthority("ROLE_MERCHANT_API")));
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);

            } catch (AppException ex) {
                // Same approach as the JWT filter: do not throw here. The entry point turns the
                // stored error into the 401/403 JSON response when the endpoint needs authentication.
                request.setAttribute(JwtAuthFilter.AUTH_ERROR_ATTRIBUTE, ex);
            }
        }
        chain.doFilter(request, response);
    }
}