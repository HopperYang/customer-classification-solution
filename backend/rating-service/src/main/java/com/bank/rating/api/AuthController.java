package com.bank.rating.api;

import com.bank.rating.api.dto.LoginRequest;
import com.bank.rating.api.dto.LoginResponse;
import com.bank.rating.security.DemoUser;
import com.bank.rating.security.DemoUserStore;
import com.bank.rating.security.JwtService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final JwtService jwtService;
    private final DemoUserStore demoUserStore;

    public AuthController(JwtService jwtService, DemoUserStore demoUserStore) {
        this.jwtService = jwtService;
        this.demoUserStore = demoUserStore;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return demoUserStore.authenticate(request.username(), request.password())
                .map(this::toLoginResponse)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(401).build());
    }

    @GetMapping("/me")
    public ResponseEntity<LoginResponse> me(@RequestHeader("Authorization") String auth) {
        String token = auth.replace("Bearer ", "");
        if (!jwtService.isValid(token)) {
            return ResponseEntity.status(401).build();
        }
        String username = jwtService.extractUsername(token);
        return demoUserStore.findByUsername(username)
                .map(user -> new LoginResponse(
                        token,
                        user.username(),
                        user.userId(),
                        user.authorities().isEmpty() ? null : user.authorities().get(0),
                        user.authorities()))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.ok(new LoginResponse(
                        token,
                        username,
                        jwtService.extractUserId(token),
                        jwtService.extractRole(token),
                        jwtService.extractAuthorities(token))));
    }

    private LoginResponse toLoginResponse(DemoUser user) {
        String token = jwtService.generateToken(user.userId(), user.username(), user.authorities());
        String role = user.authorities().isEmpty() ? null : user.authorities().get(0);
        return new LoginResponse(token, user.username(), user.userId(), role, user.authorities());
    }
}
