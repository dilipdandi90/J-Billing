package com.jbilling.controller;

import com.jbilling.config.CurrentUser;
import com.jbilling.dto.AuthDtos.*;
import com.jbilling.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/auth/signup")
    public AuthResponse signup(@Valid @RequestBody SignupRequest req) {
        return auth.signup(req);
    }

    @PostMapping("/auth/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req) {
        return auth.login(req);
    }

    @GetMapping("/me")
    public AuthResponse me() {
        return auth.me(CurrentUser.id());
    }

    @PostMapping("/me/password")
    public Map<String, String> changePassword(@Valid @RequestBody ChangePasswordRequest req) {
        auth.changePassword(CurrentUser.id(), req);
        return Map.of("message", "Password updated");
    }
}
