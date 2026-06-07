package com.clouddrive.service.impl;

import com.clouddrive.audit.AuditService;
import com.clouddrive.domain.entity.RefreshToken;
import com.clouddrive.domain.entity.User;
import com.clouddrive.domain.enums.Role;
import com.clouddrive.dto.auth.AuthResponse;
import com.clouddrive.dto.auth.LoginRequest;
import com.clouddrive.dto.auth.RefreshTokenRequest;
import com.clouddrive.dto.auth.RegisterRequest;
import com.clouddrive.exception.ConflictException;
import com.clouddrive.exception.UnauthorizedException;
import com.clouddrive.mapper.CloudDriveMapper;
import com.clouddrive.repository.UserRepository;
import com.clouddrive.security.AppUserPrincipal;
import com.clouddrive.security.JwtService;
import com.clouddrive.service.AuthService;
import com.clouddrive.service.RefreshTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final CloudDriveMapper mapper;
    private final AuditService auditService;

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmailIgnoreCase(request.email())) {
            throw new ConflictException("Email is already registered");
        }

        User user = userRepository.save(User.builder()
                .email(request.email().trim().toLowerCase())
                .password(passwordEncoder.encode(request.password()))
                .role(Role.USER)
                .build());

        auditService.registrationSucceeded(user);
        return tokenResponse(user, refreshTokenService.create(user));
    }

    @Override
    @Transactional
    public AuthResponse login(LoginRequest request) {
        try {
            authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(
                    request.email(),
                    request.password()
            ));
        } catch (BadCredentialsException ex) {
            auditService.loginFailed(request.email());
            throw new UnauthorizedException("Invalid email or password");
        }

        User user = userRepository.findByEmailIgnoreCase(request.email())
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));
        auditService.loginSucceeded(user);
        return tokenResponse(user, refreshTokenService.create(user));
    }

    @Override
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthResponse refresh(RefreshTokenRequest request) {
        RefreshToken rotated = refreshTokenService.rotate(request.refreshToken());
        auditService.refreshSucceeded(rotated.getUser());
        return tokenResponse(rotated.getUser(), rotated);
    }

    private AuthResponse tokenResponse(User user, RefreshToken refreshToken) {
        AppUserPrincipal principal = AppUserPrincipal.from(user);
        return new AuthResponse(
                jwtService.generateAccessToken(principal),
                refreshToken.getToken(),
                "Bearer",
                jwtService.accessTokenTtlSeconds(),
                mapper.toUserResponse(user)
        );
    }
}
