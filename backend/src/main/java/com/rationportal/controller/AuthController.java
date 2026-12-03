package com.rationportal.controller;

import com.rationportal.model.User;
import com.rationportal.repository.UserRepository;
import com.rationportal.repository.FpsDealerApplicationRepository;
import com.rationportal.service.MailService;
import com.rationportal.security.AdminTotp;
import com.rationportal.security.JwtService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final MailService mailService;
    private final FpsDealerApplicationRepository dealerApplications;
    private final AdminTotp adminTotp;

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    public AuthController(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthenticationManager authenticationManager,
            MailService mailService,
            FpsDealerApplicationRepository dealerApplications,
            AdminTotp adminTotp
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
        this.mailService = mailService;
        this.dealerApplications = dealerApplications;
        this.adminTotp = adminTotp;
    }

    @PostMapping("/check-email")
    public ResponseEntity<?> checkEmail(
            @RequestBody Map<String, String> request
    ) {
        if (request == null) return ResponseEntity.badRequest().body(Map.of("message", "Please provide an email address."));


        String email = requestValue(request, "email", "")
                .trim()
                .toLowerCase(java.util.Locale.ROOT);

        if (email.isBlank()
                || email.length() > 150
                || !EMAIL_PATTERN.matcher(email).matches()) {

            return ResponseEntity.badRequest().body(
                    Map.of(
                            "available", false,
                            "message",
                            "Please enter a valid email address."
                    )
            );
        }

        boolean exists =
                userRepository.findByEmail(email).isPresent();

        if (exists) {

            return ResponseEntity.ok(
                    Map.of(
                            "available", false,
                            "message",
                            "Email already registered."
                    )
            );
        }

        return ResponseEntity.ok(
                Map.of(
                        "available", true,
                        "message",
                        "Email is available."
                )
        );
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(
            @RequestBody Map<String, String> request
    ) {
        if (request == null) return ResponseEntity.badRequest().body(Map.of("message", "Registration details are required."));


        String name =
                requestValue(request, "fullName", "")
                        .trim();

        String email =
                requestValue(request, "email", "")
                        .trim()
                        .toLowerCase(java.util.Locale.ROOT);

        String password =
                requestValue(request, "password", "");

        String termsAccepted =
                requestValue(request, "termsAccepted", "false");

        /*
         * ========================================================
         * TERMS & CONDITIONS - SERVER-SIDE ENFORCEMENT
         * ========================================================
         *
         * A citizen account cannot be created unless the
         * Terms & Conditions have explicitly been accepted.
         */
        if (!"true".equalsIgnoreCase(
                termsAccepted.trim()
        )) {

            return ResponseEntity.badRequest().body(
                    Map.of(
                            "message",
                            "Terms & Conditions acceptance is required."
                    )
            );
        }

        if (name.isBlank() || name.length() > 120) {

            return ResponseEntity.badRequest().body(
                    Map.of(
                            "message",
                            "Full name is required."
                    )
            );
        }

        if (email.isBlank()
                || email.length() > 150
                || !EMAIL_PATTERN.matcher(email).matches()) {

            return ResponseEntity.badRequest().body(
                    Map.of(
                            "message",
                            "Please enter a valid email address."
                    )
            );
        }

        if (password.length() < 8 || !passwordWithinBcryptLimit(password)) {

            return ResponseEntity.badRequest().body(
                    Map.of(
                            "message",
                            "Password must contain 8 to 72 UTF-8 bytes."
                    )
            );
        }

        if (userRepository.findByEmail(email).isPresent()) {

            return ResponseEntity.badRequest().body(
                    Map.of(
                            "message",
                            "Email already registered."
                    )
            );
        }

        User user = new User();

        user.setFullName(name);
        user.setEmail(email);

        user.setPasswordHash(
                passwordEncoder.encode(password)
        );

        /*
         * Citizen self-registration can NEVER create
         * an administrator account.
         */
        user.setRole("CITIZEN");
        user.setStatus("ACTIVE");

        userRepository.save(user);

        return ResponseEntity.ok(
                Map.of(
                        "message",
                        "Registration successful."
                )
        );
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(
            @RequestBody Map<String, String> request
    ) {
        if (request == null) return ResponseEntity.badRequest().body(Map.of("message", "Email and password are required."));


        String email =
                requestValue(request, "email", "")
                        .trim()
                        .toLowerCase(java.util.Locale.ROOT);

        String password =
                requestValue(request, "password", "");
        String portal = requestValue(request, "portal", "GENERAL").trim().toUpperCase(java.util.Locale.ROOT);
        if (email.isBlank()
                || email.length() > 150
                || !EMAIL_PATTERN.matcher(email).matches()
                || password.isBlank()) {
            return ResponseEntity.badRequest().body(
                    Map.of("message", "Please enter a valid email address and password."));
        }
        User existingUser = userRepository.findByEmail(email).orElse(null);
        try {
            if (existingUser != null && "FPS_DEALER".equalsIgnoreCase(existingUser.getRole())
                    && !"ACTIVE".equalsIgnoreCase(existingUser.getStatus())
                    && passwordEncoder.matches(password, existingUser.getPasswordHash())) {
                return dealerStatus(existingUser);
            }

            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            email,
                            password
                    )
            );

            User user =
                    userRepository
                            .findByEmail(email)
                            .orElseThrow();

            boolean dealer = "FPS_DEALER".equalsIgnoreCase(user.getRole());
            if (dealer && !"FPS_DEALER".equals(portal)) {
                return ResponseEntity.status(403).body(Map.of("message", "Please use the separate Ration Shop Login page."));
            }
            if (!dealer && "FPS_DEALER".equals(portal)) {
                return ResponseEntity.status(403).body(Map.of("message", "This account is not registered as a ration-shop dealer."));
            }

            if ("ADMIN".equalsIgnoreCase(user.getRole()) && adminTotp.enabled()) {
                String code = requestValue(request, "totp", "").trim();
                if (!adminTotp.verify(user.getEmail(), code)) {
                    return ResponseEntity.status(401).body(Map.of(
                            "code", "ADMIN_MFA_REQUIRED",
                            "message", "Enter a current six-digit code from your authenticator app."
                    ));
                }
            }

            String previousHash = user.getPasswordHash();
            if (previousHash != null && passwordEncoder.upgradeEncoding(previousHash)) {
                userRepository.upgradePasswordHash(user.getEmail(), previousHash, passwordEncoder.encode(password));
            }

            String token =
                    jwtService.generateToken(
                            user.getEmail(),
                            user.getRole()
                    );

            /*
             * Security notification after successful
             * authentication.
             *
             * Email failure must never block login.
             */
            try {

                mailService.sendLoginNotificationEmail(
                        user.getEmail(),
                        user.getFullName()
                );

            } catch (Exception mailException) {

                System.err.println("LOGIN_NOTIFICATION_FAILED errorType="
                        + mailException.getClass().getSimpleName());
            }

            return ResponseEntity.ok(
                    Map.of(
                            "token", token,
                            "fullName", user.getFullName(),
                            "role", user.getRole()
                    )
            );

        } catch (Exception e) {

            return ResponseEntity
                    .status(401)
                    .body(
                            Map.of(
                                    "message",
                                    "Invalid email or password"
                            )
                    );
        }
    }

    private ResponseEntity<?> dealerStatus(User user) {
        if ("PENDING".equalsIgnoreCase(user.getStatus())) {
            return ResponseEntity.status(403).body(Map.of("code", "DEALER_PENDING", "message",
                    "Your application is pending administrator approval."));
        }
        if ("REJECTED".equalsIgnoreCase(user.getStatus())) {
            String reason = dealerApplications.findByEmailIgnoreCase(user.getEmail())
                    .map(application -> application.getRejectionReason()).orElse("");
            String message = reason.isBlank()
                    ? "Your ration-shop dealer application was rejected. Contact the administrator for details."
                    : "Your dealer application was rejected: " + reason;
            return ResponseEntity.status(403).body(Map.of("code", "DEALER_REJECTED", "message", message));
        }
        return ResponseEntity.status(403).body(Map.of("message",
                "Your dealer account is not active. Please contact the administrator."));
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(
            org.springframework.security.core.Authentication authentication
    ) {

        if (
                authentication == null ||
                !authentication.isAuthenticated()
        ) {

            return ResponseEntity
                    .status(401)
                    .body(
                            Map.of(
                                    "message",
                                    "Authentication required."
                            )
                    );
        }

        User user =
                userRepository
                        .findByEmail(
                                authentication
                                        .getName()
                                        .trim()
                                        .toLowerCase(java.util.Locale.ROOT)
                        )
                        .orElse(null);

        if (user == null) {

            return ResponseEntity
                    .status(401)
                    .body(
                            Map.of(
                                    "message",
                                    "Authenticated user not found."
                            )
                    );
        }

        return ResponseEntity.ok(
                Map.of(
                        "email",
                        user.getEmail(),

                        "fullName",
                        user.getFullName(),

                        "role",
                        user.getRole(),

                        "status",
                        user.getStatus()
                )
        );
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(
            @RequestBody Map<String, String> request
    ) {
        if (request == null) return ResponseEntity.badRequest().body(Map.of("message", "Please enter a valid email address."));


        String email =
                requestValue(request, "email", "")
                        .trim()
                        .toLowerCase(java.util.Locale.ROOT);

        if (
                email.isBlank()
                        || email.length() > 150
                        || !EMAIL_PATTERN
                        .matcher(email)
                        .matches()
        ) {

            return ResponseEntity.badRequest().body(
                    Map.of(
                            "message",
                            "Please enter a valid email address."
                    )
            );
        }

        User user =
                userRepository
                        .findByEmail(email)
                        .orElse(null);

        final String publicMessage = "If an account exists for this email, password reset instructions will be provided.";

        /* Use the same public response for registered and unknown email addresses. */
        if (user == null) {
            return ResponseEntity.ok(Map.of("message", publicMessage));
        }

        String resetToken =
                UUID.randomUUID().toString();

        LocalDateTime expiry =
                LocalDateTime.now()
                        .plusMinutes(15);

        user.setResetPasswordToken(
                hashResetToken(resetToken)
        );

        user.setResetPasswordTokenExpiry(
                expiry
        );

        userRepository.save(user);

        try {
            mailService.sendPasswordResetEmail(email, resetToken);
        } catch (Exception mailException) {
            // Never leave a reset credential active when its delivery has failed.
            user.setResetPasswordToken(null);
            user.setResetPasswordTokenExpiry(null);
            userRepository.save(user);
            System.err.println("PASSWORD RESET EMAIL WARNING: delivery failed (" + mailException.getClass().getSimpleName() + ").");
        }

        return ResponseEntity.ok(Map.of("message", publicMessage));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(
            @RequestBody Map<String, String> request
    ) {
        if (request == null) return ResponseEntity.badRequest().body(Map.of("message", "Reset token and new password are required."));


        String token =
                requestValue(request, "token", "")
                        .trim();

        String newPassword =
                requestValue(request, "newPassword", "");

        String termsAccepted =
                requestValue(request, "termsAccepted", "false");

        /*
         * ========================================================
         * TERMS & CONDITIONS - SERVER-SIDE ENFORCEMENT
         * ========================================================
         *
         * Changing a password through the password-reset
         * workflow requires explicit Terms acceptance.
         */
        if (!"true".equalsIgnoreCase(
                termsAccepted.trim()
        )) {

            return ResponseEntity.badRequest().body(
                    Map.of(
                            "message",
                            "Terms & Conditions acceptance is required."
                    )
            );
        }

        if (token.isBlank()) {

            return ResponseEntity.badRequest().body(
                    Map.of(
                            "message",
                            "Reset token is required."
                    )
            );
        }

        if (
                newPassword.isBlank()
                        || newPassword.length() < 8
                        || !passwordWithinBcryptLimit(newPassword)
        ) {

            return ResponseEntity.badRequest().body(
                    Map.of(
                            "message",
                            "Password must contain 8 to 72 UTF-8 bytes."
                    )
            );
        }

        User user =
                userRepository
                        .findByResetPasswordToken(hashResetToken(token))
                        .orElse(null);

        if (user == null) {

            return ResponseEntity.badRequest().body(
                    Map.of(
                            "message",
                            "Invalid or expired reset token."
                    )
            );
        }

        if (
                user.getResetPasswordTokenExpiry() == null
                        || user
                        .getResetPasswordTokenExpiry()
                        .isBefore(
                                LocalDateTime.now()
                        )
        ) {

            return ResponseEntity.badRequest().body(
                    Map.of(
                            "message",
                            "Invalid or expired reset token."
                    )
            );
        }

        user.setPasswordHash(
                passwordEncoder.encode(
                        newPassword
                )
        );

        /*
         * Reset tokens are single-use.
         */
        user.setResetPasswordToken(
                null
        );

        user.setResetPasswordTokenExpiry(
                null
        );

        userRepository.save(user);

        return ResponseEntity.ok(
                Map.of(
                        "message",
                        "Password reset successfully."
                )
        );
    }

    private String requestValue(Map<String, String> request, String key, String defaultValue) {
        String value = request.get(key);
        return value == null ? defaultValue : value;
    }
    private boolean passwordWithinBcryptLimit(String password) {
        return password != null && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    private String hashResetToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Secure password-reset token processing is unavailable.");
        }
    }

}
