package com.bank.rating.api;

import com.bank.rating.api.dto.LoginRequest;
import com.bank.rating.api.dto.LoginResponse;
import com.bank.rating.security.JwtService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final JwtService jwtService;

    public AuthController(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        if (!"admin".equals(request.username()) || !"admin123".equals(request.password())) {
            return ResponseEntity.status(401).build();
        }
        String token = jwtService.generateToken(request.username(), "RULE_PUBLISHER");
        return ResponseEntity.ok(new LoginResponse(token, request.username(), "RULE_PUBLISHER"));
    }

    @GetMapping("/me")
    public ResponseEntity<LoginResponse> me(@RequestHeader("Authorization") String auth) {
        String token = auth.replace("Bearer ", "");
        String username = jwtService.extractUsername(token);
        String role = jwtService.extractRole(token);
        return ResponseEntity.ok(new LoginResponse(token, username, role));
    }
}
