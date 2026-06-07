package com.clouddrive.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clouddrive.audit.AuditService;
import com.clouddrive.domain.entity.RefreshToken;
import com.clouddrive.domain.entity.User;
import com.clouddrive.domain.enums.Role;
import com.clouddrive.dto.auth.RegisterRequest;
import com.clouddrive.exception.ConflictException;
import com.clouddrive.mapper.CloudDriveMapper;
import com.clouddrive.repository.UserRepository;
import com.clouddrive.security.JwtService;
import com.clouddrive.service.impl.AuthServiceImpl;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JwtService jwtService;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private AuditService auditService;

    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        authService = new AuthServiceImpl(
                userRepository,
                passwordEncoder,
                authenticationManager,
                jwtService,
                refreshTokenService,
                new CloudDriveMapper(),
                auditService
        );
    }

    @Test
    void registerHashesPasswordAndReturnsTokens() {
        UUID userId = UUID.randomUUID();
        when(userRepository.existsByEmailIgnoreCase("dev@example.com")).thenReturn(false);
        when(passwordEncoder.encode("correct-password")).thenReturn("bcrypt");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(userId);
            return user;
        });
        when(refreshTokenService.create(any(User.class))).thenAnswer(invocation -> RefreshToken.builder()
                .user(invocation.getArgument(0))
                .token("refresh-token")
                .expiresAt(Instant.now().plusSeconds(3600))
                .build());
        when(jwtService.generateAccessToken(any())).thenReturn("access-token");
        when(jwtService.accessTokenTtlSeconds()).thenReturn(900L);

        var response = authService.register(new RegisterRequest("dev@example.com", "correct-password"));

        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(response.refreshToken()).isEqualTo("refresh-token");
        assertThat(response.user().id()).isEqualTo(userId);
        assertThat(response.user().role()).isEqualTo(Role.USER);
        verify(passwordEncoder).encode("correct-password");
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(userRepository.existsByEmailIgnoreCase("dev@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(new RegisterRequest("dev@example.com", "correct-password")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already registered");
    }
}
