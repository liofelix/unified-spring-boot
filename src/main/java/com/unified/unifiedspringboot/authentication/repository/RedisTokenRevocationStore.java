package com.unified.unifiedspringboot.authentication.repository;

import com.unified.unifiedspringboot.authentication.handler.SecurityErrorHandler;

import java.time.Duration;
import java.time.Instant;

import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class RedisTokenRevocationStore {

    private static final String REVOKED_TOKEN_KEY_PREFIX = "unified-spring-boot:auth:revoked:";

    private final StringRedisTemplate redisTemplate;

    public RedisTokenRevocationStore(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public boolean isRevoked(String tokenId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(REVOKED_TOKEN_KEY_PREFIX + tokenId));
    }

    public void revoke(Jwt token) {
        Duration remaining = Duration.between(Instant.now(), token.getExpiresAt());
        if (remaining.isNegative() || remaining.isZero()) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(REVOKED_TOKEN_KEY_PREFIX + token.getId(), "1", remaining.plusMillis(1));
        } catch (DataAccessException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    SecurityErrorHandler.UNAVAILABLE_MESSAGE, exception);
        }
    }

}
