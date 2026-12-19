package com.smartfinagent.service;

import com.smartfinagent.dto.AuthResponse;
import com.smartfinagent.dto.LoginRequest;
import com.smartfinagent.dto.RegisterRequest;
import com.smartfinagent.dto.UserProfileResponse;
import com.smartfinagent.entity.RefreshToken;
import com.smartfinagent.entity.UserAccount;
import com.smartfinagent.exception.AuthException;
import com.smartfinagent.exception.ConflictException;
import com.smartfinagent.repository.RefreshTokenRepository;
import com.smartfinagent.repository.UserAccountRepository;
import com.smartfinagent.security.JwtProperties;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final String DEFAULT_ROLE = "USER";
    private static final String INVALID_CREDENTIALS_MESSAGE = "Invalid email or password";
    private static final int REFRESH_TOKEN_BYTES = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Base64.Encoder BASE64_URL_ENCODER = Base64.getUrlEncoder().withoutPadding();

    private final UserAccountRepository userAccountRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final JwtProperties jwtProperties;
    private final Clock clock;

    public AuthService(
            UserAccountRepository userAccountRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            JwtProperties jwtProperties,
            Clock clock
    ) {
        this.userAccountRepository = userAccountRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.jwtProperties = jwtProperties;
        this.clock = clock;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = UserAccount.normalizeEmail(request.email());
        if (userAccountRepository.existsByEmail(email)) {
            throw new ConflictException("An account with this email already exists");
        }
        String passwordHash = passwordEncoder.encode(request.password());
        UserAccount user = userAccountRepository.save(
                new UserAccount(email, passwordHash, request.displayName(), DEFAULT_ROLE));
        return issueTokens(user);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String email = UserAccount.normalizeEmail(request.email());
        UserAccount user = userAccountRepository.findByEmail(email)
                .orElseThrow(() -> new AuthException(INVALID_CREDENTIALS_MESSAGE));
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new AuthException(INVALID_CREDENTIALS_MESSAGE);
        }
        return issueTokens(user);
    }

    @Transactional(noRollbackFor = AuthException.class)
    public AuthResponse refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new AuthException("Invalid or expired refresh token");
        }
        Instant now = Instant.now(clock);
        String tokenHash = ConfirmationService.sha256Hex(rawRefreshToken.trim());

        RefreshToken existing = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new AuthException("Invalid or expired refresh token"));

        int revoked = refreshTokenRepository.revokeActiveToken(tokenHash, now);
        if (revoked != 1) {
            if (existing.getRevokedAt() != null) {
                // Potential token reuse/theft: revoke all active sessions for this user.
                refreshTokenRepository.revokeAllActiveTokensForUser(existing.getUserId(), now);
            }
            throw new AuthException("Invalid or expired refresh token");
        }

        UserAccount user = userAccountRepository.findById(existing.getUserId())
                .orElseThrow(() -> new AuthException("Account no longer exists"));
        return issueTokens(user);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String tokenHash = ConfirmationService.sha256Hex(rawRefreshToken.trim());
        refreshTokenRepository.revokeActiveToken(tokenHash, Instant.now(clock));
    }

    private AuthResponse issueTokens(UserAccount user) {
        Instant now = Instant.now(clock);
        Instant accessExpiresAt = now.plus(jwtProperties.accessTokenMinutes(), ChronoUnit.MINUTES);
        Instant refreshExpiresAt = now.plus(jwtProperties.refreshTokenDays(), ChronoUnit.DAYS);

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(jwtProperties.issuer())
                .issuedAt(now)
                .expiresAt(accessExpiresAt)
                .subject(user.getId().toString())
                .claim("scope", "ROLE_" + user.getRole())
                .claim("roles", List.of(user.getRole()))
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String accessToken = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        String rawRefreshToken = generateOpaqueRefreshToken();
        String refreshTokenHash = ConfirmationService.sha256Hex(rawRefreshToken);
        refreshTokenRepository.save(new RefreshToken(user.getId(), refreshTokenHash, now, refreshExpiresAt));

        return new AuthResponse(
                accessToken,
                rawRefreshToken,
                "Bearer",
                accessExpiresAt,
                UserProfileResponse.from(user)
        );
    }

    private String generateOpaqueRefreshToken() {
        byte[] bytes = new byte[REFRESH_TOKEN_BYTES];
        SECURE_RANDOM.nextBytes(bytes);
        return BASE64_URL_ENCODER.encodeToString(bytes);
    }
}
