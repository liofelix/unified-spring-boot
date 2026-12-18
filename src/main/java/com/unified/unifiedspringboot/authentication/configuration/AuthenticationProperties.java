package com.unified.unifiedspringboot.authentication.configuration;

import java.time.Duration;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("app.auth")
public record AuthenticationProperties(@NotBlank String signingKey, @NotBlank String issuer, @NotNull Duration accessTokenTtl) {

    public AuthenticationProperties {
        if (accessTokenTtl != null && (accessTokenTtl.isNegative() || accessTokenTtl.toSeconds() < 1)) {
            throw new IllegalArgumentException("Access token TTL must be at least one second");
        }
    }

}
