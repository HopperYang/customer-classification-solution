package com.bank.rating.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;

@Component
public class CurrentUserService {

    private final DemoUserStore demoUserStore;

    public CurrentUserService(DemoUserStore demoUserStore) {
        this.demoUserStore = demoUserStore;
    }

    public AuthenticatedUser requireUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null) {
            throw new IllegalStateException("未登录");
        }
        String username = auth.getName();
        String userId = demoUserStore.findByUsername(username)
                .map(DemoUser::userId)
                .orElse(username);
        List<String> authorities = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
        return new AuthenticatedUser(userId, username, authorities);
    }

    public boolean hasAuthority(AuthenticatedUser user, String authority) {
        return user.authorities().contains(authority);
    }

    public record AuthenticatedUser(String userId, String username, Collection<String> authorities) {
    }
}
