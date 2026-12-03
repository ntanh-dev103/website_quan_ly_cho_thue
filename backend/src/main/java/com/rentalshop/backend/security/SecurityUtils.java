package com.rentalshop.backend.security;

import com.rentalshop.backend.auth.entity.Role;
import com.rentalshop.backend.auth.entity.User;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component("securityUtils")
public class SecurityUtils {

    public Optional<User> getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CustomUserDetails userDetails) {
            return Optional.ofNullable(userDetails.getUser());
        }
        return Optional.empty();
    }

    public Optional<Long> getCurrentUserId() {
        return getCurrentUser().map(User::getId);
    }

    public boolean hasRole(Role role) {
        return getCurrentUser().map(u -> u.getRole() == role).orElse(false);
    }

    public boolean isAdmin() {
        return hasRole(Role.ADMIN);
    }

    public boolean isMerchant() {
        return hasRole(Role.MERCHANT) || isAdmin();
    }

    public boolean isCurrentUser(Long userId) {
        if (userId == null) return false;
        if (isAdmin()) return true;
        return getCurrentUserId().map(userId::equals).orElse(false);
    }
}

