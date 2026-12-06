package tn.esprit.pi5eme.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.dto.*;
import tn.esprit.pi5eme.entity.PasswordResetToken;
import tn.esprit.pi5eme.entity.Role;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.EmailAlreadyExistsException;
import tn.esprit.pi5eme.exception.InvalidTokenException;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.repository.PasswordResetTokenRepository;
import tn.esprit.pi5eme.repository.UserRepository;
import tn.esprit.pi5eme.security.JwtUtils;
import tn.esprit.pi5eme.security.UserDetailsImpl;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthServiceImpl implements IAuthService {

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtUtils jwtUtils;
    private final PasswordResetEmailService passwordResetEmailService;

    @Override
    @Transactional
    public UserResponse register(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.getEmail());
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new EmailAlreadyExistsException("An account with email " + request.getEmail() + " already exists");
        }

        User user = User.builder()
                .firstName(request.getFirstName().trim())
                .lastName(request.getLastName().trim())
                .email(normalizedEmail)
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.ROLE_USER)
                .enabled(true)
                .accountNonLocked(true)
                .build();

        User savedUser = userRepository.save(user);
        log.info("New user registered successfully: {}", savedUser.getEmail());
        return UserResponse.fromEntity(savedUser);
    }

    @Override
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.getEmail());
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        normalizedEmail,
                        request.getPassword()
                )
        );

        UserDetailsImpl userPrincipal = (UserDetailsImpl) authentication.getPrincipal();
        String jwt = jwtUtils.generateJwtToken(authentication);

        User user = userRepository.findById(userPrincipal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        String refreshToken = jwtUtils.generateRefreshToken(
                user.getEmail(), user.getId(), user.getRole().name());

        log.info("User logged in successfully: {}", user.getEmail());

        return AuthResponse.builder()
                .token(jwt)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(jwtUtils.getExpirationDurationMs() / 1000)
                .refreshExpiresIn(jwtUtils.getRefreshExpirationDurationMs() / 1000)
                .user(UserResponse.fromEntity(user))
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public AuthResponse refreshToken(RefreshTokenRequest request) {
        String email = jwtUtils.validateRefreshTokenAndGetEmail(request.getRefreshToken());
        if (email == null || email.isBlank()) {
            throw new BadCredentialsException("Invalid or expired refresh token");
        }

        User user = userRepository.findByEmailIgnoreCase(normalizeEmail(email))
                .orElseThrow(() -> new BadCredentialsException("Session account not found"));

        if (!user.isEnabled()) {
            throw new DisabledException("User account is disabled");
        }
        if (!user.isAccountNonLocked()) {
            throw new LockedException("User account is locked");
        }

        String newAccessToken = jwtUtils.generateTokenFromUsername(
                user.getEmail(), user.getId(), user.getRole().name());
        String newRefreshToken = jwtUtils.generateRefreshToken(
                user.getEmail(), user.getId(), user.getRole().name());

        log.info("Session token refreshed for userId={}", user.getId());

        return AuthResponse.builder()
                .token(newAccessToken)
                .refreshToken(newRefreshToken)
                .tokenType("Bearer")
                .expiresIn(jwtUtils.getExpirationDurationMs() / 1000)
                .refreshExpiresIn(jwtUtils.getRefreshExpirationDurationMs() / 1000)
                .user(UserResponse.fromEntity(user))
                .build();
    }

    @Override
    @Transactional
    public void forgotPassword(ForgotPasswordRequest request) {
        String email = normalizeEmail(request.getEmail());
        Optional<User> userOpt = userRepository.findByEmailIgnoreCase(email);
        if (userOpt.isEmpty()) return;
        User user = userOpt.get();

        Optional<PasswordResetToken> existing = tokenRepository.findByUserId(user.getId());
        if (existing.isPresent() && existing.get().getCreatedAt() != null
                && existing.get().getCreatedAt().isAfter(Instant.now().minus(1, ChronoUnit.MINUTES))) return;

        // Generate 32-character secure reset token
        String token = UUID.randomUUID().toString().replace("-", "");
        Instant expiryDate = Instant.now().plus(15, ChronoUnit.MINUTES);

        PasswordResetToken resetToken = existing.orElseGet(() -> PasswordResetToken.builder().user(user).build());
        resetToken.setToken(token);
        resetToken.setExpiryDate(expiryDate);
        resetToken.setCreatedAt(Instant.now());
        resetToken.setUsed(false);

        tokenRepository.saveAndFlush(resetToken);
        if (!passwordResetEmailService.send(user.getEmail(), token)) {
            resetToken.setUsed(true);
            tokenRepository.save(resetToken);
            log.warn("Password reset email could not be sent for userId={} (SMTP unavailable). Use admin reset link endpoint POST /api/users/{}/password-reset-link.",
                    user.getId(), user.getId());
        } else {
            log.info("Password reset email requested for account.");
        }
    }

    @Override
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("New password and confirm password do not match");
        }

        String tokenValue = request.getToken() == null ? "" : request.getToken().trim();
        PasswordResetToken resetToken = tokenRepository.findByToken(tokenValue)
                .orElseThrow(() -> new InvalidTokenException("Invalid or non-existent password reset token"));

        if (resetToken.isUsed()) {
            throw new InvalidTokenException("This password reset token has already been used");
        }

        if (resetToken.isExpired()) {
            throw new InvalidTokenException("This password reset token has expired. Please request a new one.");
        }

        User user = resetToken.getUser();
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        resetToken.setUsed(true);
        tokenRepository.save(resetToken);

        log.info("Password successfully reset for user: {}", user.getEmail());
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}

