package com.unified.unifiedspringboot.authentication.controller;

import com.unified.unifiedspringboot.authentication.repository.RedisTokenRevocationStore;
import com.unified.unifiedspringboot.authentication.request.LoginRequest;
import com.unified.unifiedspringboot.authentication.response.LoginResponse;
import com.unified.unifiedspringboot.authentication.service.AuthenticationService;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthenticationController {

    private final AuthenticationService authenticationService;
    private final RedisTokenRevocationStore tokenRevocationStore;

    AuthenticationController(AuthenticationService authenticationService, RedisTokenRevocationStore tokenRevocationStore) {
        this.authenticationService = authenticationService;
        this.tokenRevocationStore = tokenRevocationStore;
    }

    @PostMapping("/login")
    LoginResponse login(@Valid @RequestBody LoginRequest loginRequest) {
        return authenticationService.login(loginRequest);
    }

    @PostMapping("/logout")
    void logout(@AuthenticationPrincipal Jwt jwt) {
        tokenRevocationStore.revoke(jwt);
    }

}
