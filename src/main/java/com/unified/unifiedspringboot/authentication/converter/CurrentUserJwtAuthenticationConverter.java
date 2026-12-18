package com.unified.unifiedspringboot.authentication.converter;

import com.unified.unifiedspringboot.authentication.handler.SecurityErrorHandler;
import com.unified.unifiedspringboot.authentication.repository.RedisTokenRevocationStore;
import com.unified.unifiedspringboot.identity.entity.Role;
import com.unified.unifiedspringboot.identity.repository.UserRepository;

import java.util.UUID;

import org.springframework.core.convert.converter.Converter;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
public class CurrentUserJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UserRepository userRepository;
    private final RedisTokenRevocationStore tokenRevocationStore;

    public CurrentUserJwtAuthenticationConverter(UserRepository userRepository, RedisTokenRevocationStore tokenRevocationStore) {
        this.userRepository = userRepository;
        this.tokenRevocationStore = tokenRevocationStore;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt token) {
        try {
            if (tokenRevocationStore.isRevoked(token.getId())) {
                throw new OAuth2AuthenticationException("invalid_token");
            }
        } catch (DataAccessException exception) {
            throw new OAuth2AuthenticationException(new OAuth2Error(SecurityErrorHandler.UNAVAILABLE_CODE), exception);
        }

        var user = userRepository.findActiveWithRolesById(UUID.fromString(token.getSubject()))
                .orElseThrow(() -> new OAuth2AuthenticationException("invalid_token"));
        var authorities = user.getRoles().stream()
                .filter(Role::isActive)
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role.getCode()))
                .toList();
        return new JwtAuthenticationToken(token, authorities);
    }

}
