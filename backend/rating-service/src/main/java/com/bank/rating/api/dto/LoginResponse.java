package com.bank.rating.api.dto;

import java.util.List;

public record LoginResponse(
        String token,
        String username,
        String userId,
        String role,
        List<String> authorities) {
}
