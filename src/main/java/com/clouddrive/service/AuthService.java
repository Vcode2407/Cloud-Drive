package com.clouddrive.service;

import com.clouddrive.dto.auth.AuthResponse;
import com.clouddrive.dto.auth.LoginRequest;
import com.clouddrive.dto.auth.RefreshTokenRequest;
import com.clouddrive.dto.auth.RegisterRequest;

public interface AuthService {

    AuthResponse register(RegisterRequest request);

    AuthResponse login(LoginRequest request);

    AuthResponse refresh(RefreshTokenRequest request);
}
