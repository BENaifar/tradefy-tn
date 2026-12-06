package tn.esprit.pi5eme.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.dto.ChangePasswordRequest;
import tn.esprit.pi5eme.dto.PasswordResetLinkResponse;
import tn.esprit.pi5eme.dto.UserCreateRequest;
import tn.esprit.pi5eme.dto.UserResponse;
import tn.esprit.pi5eme.dto.UserUpdateRequest;
import tn.esprit.pi5eme.entity.PasswordResetToken;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.EmailAlreadyExistsException;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.repository.PasswordResetTokenRepository;
import tn.esprit.pi5eme.repository.UserRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserServiceImpl implements IUserService {

    private static final long RESET_LINK_TTL_MINUTES = 15L;

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.frontend.reset-url:http://localhost:4200/reset-password}")
    private String frontendResetUrl;

    @Override
    @Transactional(readOnly = true)
    public List<UserResponse> getAllUsers() {
        return userRepository.findAll().stream()
                .map(UserResponse::fromEntity)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        return UserResponse.fromEntity(user);
    }

    @Override
    @Transactional
    public UserResponse createUser(UserCreateRequest request) {
        String email = normalizeEmail(request.getEmail());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new EmailAlreadyExistsException("A user with email " + email + " already exists");
        }

        User user = User.builder()
                .firstName(request.getFirstName().trim())
                .lastName(request.getLastName().trim())
                .email(email)
                .password(passwordEncoder.encode(request.getPassword()))
                .role(request.getRole())
                .enabled(request.isEnabled())
                .accountNonLocked(true)
                .build();

        User saved = userRepository.save(user);
        log.info("Admin created new user: {} with role: {}", saved.getEmail(), saved.getRole());
        return UserResponse.fromEntity(saved);
    }

    @Override
    @Transactional
    public UserResponse updateUser(Long id, UserUpdateRequest request) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));

        String newEmail = normalizeEmail(request.getEmail());
        if (!user.getEmail().equalsIgnoreCase(newEmail) && userRepository.existsByEmailIgnoreCase(newEmail)) {
            throw new EmailAlreadyExistsException("Email " + newEmail + " is already taken by another user");
        }

        user.setFirstName(request.getFirstName().trim());
        user.setLastName(request.getLastName().trim());
        user.setEmail(newEmail);

        if (request.getRole() != null) {
            user.setRole(request.getRole());
        }
        if (request.getEnabled() != null) {
            user.setEnabled(request.getEnabled());
        }
        if (request.getAccountNonLocked() != null) {
            user.setAccountNonLocked(request.getAccountNonLocked());
        }

        User updated = userRepository.save(user);
        log.info("User {} (id: {}) updated successfully", updated.getEmail(), updated.getId());
        return UserResponse.fromEntity(updated);
    }

    @Override
    @Transactional
    public void deleteUser(Long id, String currentAdminEmail) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));

        if (user.getEmail().equalsIgnoreCase(currentAdminEmail)) {
            throw new BadRequestException("You cannot delete your own admin account");
        }

        tokenRepository.deleteByUser(user);
        userRepository.delete(user);
        log.info("User {} deleted by admin {}", user.getEmail(), currentAdminEmail);
    }

    @Override
    @Transactional
    public UserResponse toggleUserStatus(Long id, String currentAdminEmail) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));

        if (user.getEmail().equalsIgnoreCase(currentAdminEmail)) {
            throw new BadRequestException("You cannot deactivate your own admin account");
        }

        user.setEnabled(!user.isEnabled());
        User updated = userRepository.save(user);
        log.info("User {} status toggled to: {}", updated.getEmail(), updated.isEnabled());
        return UserResponse.fromEntity(updated);
    }

    @Override
    @Transactional
    public PasswordResetLinkResponse generatePasswordResetLink(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));

        String token = UUID.randomUUID().toString().replace("-", "");
        Instant now = Instant.now();

        PasswordResetToken resetToken = tokenRepository.findByUserId(user.getId())
                .orElseGet(() -> PasswordResetToken.builder().user(user).build());
        resetToken.setToken(token);
        resetToken.setExpiryDate(now.plus(RESET_LINK_TTL_MINUTES, ChronoUnit.MINUTES));
        resetToken.setCreatedAt(now);
        resetToken.setUsed(false);

        tokenRepository.saveAndFlush(resetToken);
        log.info("Admin generated password reset link for user id={} ({})", user.getId(), user.getEmail());

        String separator = frontendResetUrl.contains("?") ? "&" : "?";
        return PasswordResetLinkResponse.builder()
                .email(user.getEmail())
                .token(token)
                .resetUrl(frontendResetUrl + separator + "token=" + token)
                .expiresInMinutes(RESET_LINK_TTL_MINUTES)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getCurrentUserProfile(String email) {
        User user = findByNormalizedEmail(email);
        return UserResponse.fromEntity(user);
    }

    @Override
    @Transactional
    public UserResponse updateCurrentUserProfile(String email, UserUpdateRequest request) {
        User user = findByNormalizedEmail(email);

        String newEmail = normalizeEmail(request.getEmail());
        if (!user.getEmail().equalsIgnoreCase(newEmail) && userRepository.existsByEmailIgnoreCase(newEmail)) {
            throw new EmailAlreadyExistsException("Email " + newEmail + " is already taken by another user");
        }

        user.setFirstName(request.getFirstName().trim());
        user.setLastName(request.getLastName().trim());
        user.setEmail(newEmail);

        // Regular users cannot escalate their role or lock flags through profile update
        User updated = userRepository.save(user);
        log.info("Profile updated for user: {}", updated.getEmail());
        return UserResponse.fromEntity(updated);
    }

    @Override
    @Transactional
    public void changePassword(String email, ChangePasswordRequest request) {
        User user = findByNormalizedEmail(email);

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new BadRequestException("Current password does not match");
        }

        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("New password and confirm password do not match");
        }

        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            throw new BadRequestException("New password cannot be identical to current password");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        log.info("Password changed successfully for user: {}", user.getEmail());
    }

    private User findByNormalizedEmail(String email) {
        String normalized = normalizeEmail(email);
        return userRepository.findByEmailIgnoreCase(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + normalized));
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}

