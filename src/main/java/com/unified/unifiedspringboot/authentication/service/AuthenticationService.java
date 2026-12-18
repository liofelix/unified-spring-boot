package com.unified.unifiedspringboot.authentication.service;

import com.unified.unifiedspringboot.authentication.request.LoginRequest;
import com.unified.unifiedspringboot.authentication.response.LoginResponse;
import com.unified.unifiedspringboot.identity.repository.UserRepository;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthenticationService {

    private static final int MAX_BCRYPT_PASSWORD_BYTES = 72;

    private final UserRepository userRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final String dummyHash;

    public AuthenticationService(UserRepository userRepository, BCryptPasswordEncoder passwordEncoder, JwtTokenService jwtTokenService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public LoginResponse login(LoginRequest loginRequest) {
        if (loginRequest.password().getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_PASSWORD_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password exceeds 72 UTF-8 bytes.");
        }
        var credentials = userRepository.findActiveLoginCredentials(loginRequest.username());
        String hash = credentials.map(UserRepository.LoginCredentials::getPasswordHash).orElse(dummyHash);
        if (!passwordEncoder.matches(loginRequest.password(), hash) || credentials.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password.");
        }
        return new LoginResponse(jwtTokenService.issue(credentials.orElseThrow().getId()));
    }

}
