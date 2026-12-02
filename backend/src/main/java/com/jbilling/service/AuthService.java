package com.jbilling.service;

import com.jbilling.config.JwtUtil;
import com.jbilling.dto.AuthDtos.*;
import com.jbilling.entity.BillingSettings;
import com.jbilling.entity.ShopProfile;
import com.jbilling.entity.User;
import com.jbilling.exception.ApiException;
import com.jbilling.repository.BillingSettingsRepository;
import com.jbilling.repository.ShopProfileRepository;
import com.jbilling.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository users;
    private final ShopProfileRepository profiles;
    private final BillingSettingsRepository settings;
    private final PasswordEncoder encoder;
    private final JwtUtil jwt;

    public AuthService(UserRepository users, ShopProfileRepository profiles,
                       BillingSettingsRepository settings, PasswordEncoder encoder, JwtUtil jwt) {
        this.users = users;
        this.profiles = profiles;
        this.settings = settings;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    @Transactional
    public AuthResponse signup(SignupRequest req) {
        String email = req.email().trim().toLowerCase();
        String mobile = req.mobile().trim();
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
        if (users.existsByMobile(mobile)) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this mobile already exists");
        }

        User u = new User();
        u.setOwnerName(req.ownerName().trim());
        u.setEmail(email);
        u.setMobile(mobile);
        u.setPassword(encoder.encode(req.password()));
        users.save(u);

        ShopProfile p = new ShopProfile();
        p.setUser(u);
        p.setShopName(req.shopName() == null || req.shopName().isBlank() ? null : req.shopName().trim());
        p.setPhone(mobile);
        p.setEmail(email);
        profiles.save(p);

        BillingSettings s = new BillingSettings();
        s.setUser(u);
        settings.save(s);

        return response(u, p);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        String id = req.identifier().trim();
        User u = (id.contains("@") ? users.findByEmailIgnoreCase(id) : users.findByMobile(id))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));
        if (!encoder.matches(req.password(), u.getPassword())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        return response(u, profiles.findByUserId(u.getId()).orElse(null));
    }

    @Transactional(readOnly = true)
    public AuthResponse me(Long userId) {
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        return response(u, profiles.findByUserId(userId).orElse(null));
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest req) {
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        if (!encoder.matches(req.currentPassword(), u.getPassword())) {
            throw ApiException.bad("Current password is incorrect");
        }
        u.setPassword(encoder.encode(req.newPassword()));
    }

    private AuthResponse response(User u, ShopProfile p) {
        String shopName = p == null ? null : p.getShopName();
        boolean complete = p != null && notBlank(p.getShopName()) && notBlank(p.getAddressLine1());
        return new AuthResponse(
                jwt.generate(u.getId(), u.getEmail()),
                new UserView(u.getId(), u.getOwnerName(), u.getEmail(), u.getMobile(), shopName),
                complete);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
