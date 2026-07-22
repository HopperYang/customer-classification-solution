package com.bank.rating.security;

import java.util.List;

public record DemoUser(
        String userId,
        String username,
        String password,
        List<String> authorities) {
}
