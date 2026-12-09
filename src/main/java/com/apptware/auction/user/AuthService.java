package com.apptware.auction.user;

import com.apptware.auction.common.BusinessException;
import com.apptware.auction.common.ErrorCode;
import com.apptware.auction.config.AppProperties;
import com.apptware.auction.security.UserPrincipal;
import com.apptware.auction.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AppProperties properties;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(UserRepository userRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       AppProperties properties,
                       Clock clock) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest request) {
        User user = userRepository.findByEmail(normalize(request.email()))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_CREDENTIALS, "Email or password is incorrect."));
        if (!user.isActive()) {
            throw new BusinessException(ErrorCode.ACCOUNT_DISABLED, "This account is disabled.");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS, "Email or password is incorrect.");
        }
        return issue(user);
    }

    @Transactional
    public AuthDtos.AuthResponse refresh(AuthDtos.RefreshRequest request) {
        RefreshToken stored = refreshTokenRepository.findByTokenHash(sha256(request.refreshToken()))
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "Refresh token is invalid."));
        if (stored.isRevoked() || stored.getExpiresAt().isBefore(OffsetDateTime.now(clock))) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "Refresh token is invalid.");
        }
        User user = stored.getUser();
        if (!user.isActive()) {
            throw new BusinessException(ErrorCode.ACCOUNT_DISABLED, "This account is disabled.");
        }
        stored.setRevoked(true);
        return issue(user);
    }

    @Transactional
    public void logout(AuthDtos.LogoutRequest request) {
        if (request == null || request.refreshToken() == null || request.refreshToken().isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHash(sha256(request.refreshToken())).ifPresent(token -> token.setRevoked(true));
    }

    @Transactional(readOnly = true)
    public AuthDtos.UserResponse me(UserPrincipal principal) {
        User user = requireActive(principal.id());
        return toResponse(user);
    }

    @Transactional
    public User createCaptain(String fullName, String email, String password) {
        validatePassword(password);
        String normalized = normalize(email);
        if (userRepository.existsByEmail(normalized)) {
            throw new BusinessException(ErrorCode.CONFLICT, "A user with this email already exists.");
        }
        User user = new User();
        user.setFullName(fullName.trim());
        user.setEmail(normalized);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setRole(Role.CAPTAIN);
        user.setActive(true);
        return userRepository.save(user);
    }

    @Transactional
    public User resolveCaptain(String fullName, String email, String password) {
        String normalized = normalize(email);
        return userRepository.findByEmail(normalized)
                .map(existing -> {
                    if (existing.getRole() != Role.CAPTAIN || !existing.isActive()) {
                        throw new BusinessException(ErrorCode.CONFLICT, "This email belongs to a user who cannot captain a team.");
                    }
                    return existing;
                })
                .orElseGet(() -> createCaptain(fullName, normalized, password));
    }

    private AuthDtos.AuthResponse issue(User user) {
        String rawRefresh = newRefreshToken();
        RefreshToken token = new RefreshToken();
        token.setUser(user);
        token.setTokenHash(sha256(rawRefresh));
        token.setExpiresAt(OffsetDateTime.now(clock).plusDays(properties.getJwt().getRefreshTokenDays()));
        token.setRevoked(false);
        refreshTokenRepository.save(token);
        UserPrincipal principal = UserPrincipal.from(user);
        return new AuthDtos.AuthResponse(jwtService.accessToken(principal), rawRefresh, jwtService.accessTokenSeconds(), toResponse(user));
    }

    private User requireActive(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "Authentication is required."));
        if (!user.isActive()) {
            throw new BusinessException(ErrorCode.ACCOUNT_DISABLED, "This account is disabled.");
        }
        return user;
    }

    private AuthDtos.UserResponse toResponse(User user) {
        return new AuthDtos.UserResponse(user.getId(), user.getFullName(), user.getEmail(), user.getRole());
    }

    private String newRefreshToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String normalize(String email) {
        return email.trim().toLowerCase();
    }

    public static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }

    public static void validatePassword(String password) {
        boolean letter = password.chars().anyMatch(Character::isLetter);
        boolean digit = password.chars().anyMatch(Character::isDigit);
        if (password.length() < 8 || !letter || !digit) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Password must be at least 8 characters and include a letter and a number.");
        }
    }
}
