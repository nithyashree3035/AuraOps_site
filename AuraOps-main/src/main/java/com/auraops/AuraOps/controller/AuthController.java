package com.auraops.AuraOps.controller;

import com.auraops.AuraOps.config.JwtProvider;
import com.auraops.AuraOps.model.User;
import com.auraops.AuraOps.repository.UserRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserRepository userRepository;
    private final JwtProvider jwtProvider;
    private final PasswordEncoder passwordEncoder;

    public AuthController(UserRepository userRepository,
                          JwtProvider jwtProvider,
                          PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.jwtProvider = jwtProvider;
        this.passwordEncoder = passwordEncoder;
    }

    // POST /api/auth/register
    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody RegisterRequest req) {
        if (userRepository.findByEmail(req.email()).isPresent()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Email already registered"));
        }

        User user = new User(req.name(), req.email(), passwordEncoder.encode(req.password()));
        userRepository.save(user);

        String token = jwtProvider.generateToken(user.getEmail(),
                Map.of("userId", user.getId(), "name", user.getName()));

        return ResponseEntity.ok(Map.of(
                "token", token,
                "user", Map.of(
                        "id", user.getId(),
                        "name", user.getName(),
                        "email", user.getEmail()
                )
        ));
    }

    // POST /api/auth/login
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest req) {
        Optional<User> optUser = userRepository.findByEmail(req.email());

        if (optUser.isEmpty() || !passwordEncoder.matches(req.password(), optUser.get().getPassword())) {
            return ResponseEntity.status(401)
                    .body(Map.of("message", "Invalid email or password"));
        }

        User user = optUser.get();
        String token = jwtProvider.generateToken(user.getEmail(),
                Map.of("userId", user.getId(), "name", user.getName()));

        return ResponseEntity.ok(Map.of(
                "token", token,
                "user", Map.of(
                        "id", user.getId(),
                        "name", user.getName(),
                        "email", user.getEmail()
                )
        ));
    }

    // ─── Request records ─────────────────────────────────
    public record RegisterRequest(String name, String email, String password) {}
    public record LoginRequest(String email, String password) {}
}
