package com.rentalshop.backend.config;

import com.rentalshop.backend.common.entity.IdempotencyKey;
import com.rentalshop.backend.common.repository.IdempotencyKeyRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class IdempotencyFilter extends OncePerRequestFilter {

    private final IdempotencyKeyRepository idempotencyKeyRepository;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
            
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String idempotencyKeyHeader = request.getHeader("Idempotency-Key");
        if (idempotencyKeyHeader == null || idempotencyKeyHeader.trim().isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        // Scope idempotency key by authenticated user and URI to prevent cross-user replay
        String principal = "anonymous";
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
            principal = auth.getName();
        }

        String rawKey = principal + ":" + request.getRequestURI() + ":" + idempotencyKeyHeader.trim();
        String scopedKey = hashKey(rawKey);

        Optional<IdempotencyKey> existingKeyOpt = idempotencyKeyRepository.findById(scopedKey);
        if (existingKeyOpt.isPresent()) {
            IdempotencyKey existingKey = existingKeyOpt.get();
            // Only replay successful cached responses (200..299)
            if (existingKey.getResponseStatus() != null && existingKey.getResponseStatus() >= 200 && existingKey.getResponseStatus() < 300) {
                response.setStatus(existingKey.getResponseStatus());
                response.setContentType("application/json");
                response.getWriter().write(existingKey.getResponseBody());
                return;
            }
        }

        ContentCachingResponseWrapper responseWrapper = new ContentCachingResponseWrapper(response);
        filterChain.doFilter(request, responseWrapper);

        int status = responseWrapper.getStatus();
        // Only cache successful idempotent operations
        if (status >= 200 && status < 300) {
            String responseBody = new String(responseWrapper.getContentAsByteArray(), StandardCharsets.UTF_8);
            IdempotencyKey newKey = IdempotencyKey.builder()
                    .idempotencyKey(scopedKey)
                    .responseBody(responseBody)
                    .responseStatus(status)
                    .build();
            try {
                idempotencyKeyRepository.save(newKey);
            } catch (Exception ignored) {
                // Ignore collision if parallel save occurs
            }
        }
        responseWrapper.copyBodyToResponse();
    }

    private String hashKey(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            return String.valueOf(input.hashCode());
        }
    }
}
