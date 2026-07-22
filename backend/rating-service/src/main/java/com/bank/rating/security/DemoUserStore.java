package com.bank.rating.security;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.bank.rating.security.RatingAuthorities.*;

/** 演示账号，模拟 SSO 已按 AD 组注入 authority。 */
@Component
public class DemoUserStore {

    private final Map<String, DemoUser> byUsername;

    public DemoUserStore() {
        List<DemoUser> users = List.of(
                new DemoUser("u_admin", "admin", "admin123",
                        List.of(MAKER, CHECKER, VIEWER, ADMIN)),
                new DemoUser("u_maker", "maker", "maker123",
                        List.of(MAKER, VIEWER)),
                new DemoUser("u_checker", "checker", "checker123",
                        List.of(CHECKER, VIEWER)));
        this.byUsername = users.stream()
                .collect(Collectors.toUnmodifiableMap(DemoUser::username, Function.identity()));
    }

    public Optional<DemoUser> authenticate(String username, String password) {
        DemoUser user = byUsername.get(username);
        if (user == null || !user.password().equals(password)) {
            return Optional.empty();
        }
        return Optional.of(user);
    }

    public Optional<DemoUser> findByUsername(String username) {
        return Optional.ofNullable(byUsername.get(username));
    }
}
