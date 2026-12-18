package com.unified.unifiedspringboot.authentication;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import com.unified.unifiedspringboot.authentication.configuration.AuthenticationProperties;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(AuthenticationIntegrationTest.ProtectedRoutes.class)
class AuthenticationIntegrationTest {

    private static final String LOGIN = "/api/auth/login";
    private static final String LOGOUT = "/api/auth/logout";
    private static final String ADMIN = "/test/auth/admin";
    private static final String PASSWORD = "test-only-password";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private BCryptPasswordEncoder passwords;

    @Autowired
    private JwtEncoder encoder;

    @Autowired
    private JwtDecoder decoder;

    @Autowired
    private AuthenticationProperties properties;

    @MockitoSpyBean
    private StringRedisTemplate redis;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private ObjectMapper mapper;

    private UUID userId;

    @BeforeEach
    void insertActiveUser() {
        userId = jdbc.queryForObject("""
                insert into users (username, password, email)
                values ('auth-test', ?, 'auth-test@example.test') returning id
                """, UUID.class, passwords.encode(PASSWORD));
    }

    @Test
    void shouldApplyRoleChangesToExistingTokenAfterLogin() throws Exception {
        String token = login();
        var claims = decoder.decode(token);
        assertThat(claims.getSubject()).isEqualTo(userId.toString());
        assertThat(claims.getClaimAsString("type")).isEqualTo("access");
        assertThat(claims.getId()).isNotBlank();

        mvc.perform(get(ADMIN).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'admin'", userId);
        entityManager.clear();
        mvc.perform(get(ADMIN).header(HttpHeaders.AUTHORIZATION, bearer(token))).andExpect(status().isOk());

        jdbc.update("update roles set is_deleted = 1 where code = 'admin'");
        entityManager.clear();
        mvc.perform(get(ADMIN).header(HttpHeaders.AUTHORIZATION, bearer(token))).andExpect(status().isForbidden());
    }

    @Test
    void shouldReturnUniformCredentialErrorsAndRejectMalformedInput() throws Exception {
        for (String body : new String[] {"""
                {"username":"auth-test","password":"wrong-password"}
                """, """
                {"username":"unknown","password":"test-only-password"}
                """}) {
            expectUnauthorizedLogin(body);
        }
        jdbc.update("update users set is_deleted = 1 where id = ?", userId);
        expectUnauthorizedLogin(loginBody());
        mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void shouldRejectMissingTokenAndSoftDeletedUser() throws Exception {
        mvc.perform(post(LOGOUT)).andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
        String token = login();
        jdbc.update("update users set is_deleted = 1 where id = ?", userId);
        mvc.perform(post(LOGOUT).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"signature", "expired", "type", "subject", "tokenId", "issuer", "expiration"})
    void shouldRejectInvalidTokens(String invalidClaim) throws Exception {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(invalidClaim.equals("issuer") ? "wrong-issuer" : properties.issuer())
                .subject(invalidClaim.equals("subject") ? "not-a-uuid" : userId.toString())
                .issuedAt(now.minusSeconds(120))
                .claim("type", invalidClaim.equals("type") ? "refresh" : "access");
        if (!invalidClaim.equals("expiration")) {
            claims.expiresAt(invalidClaim.equals("expired") ? now.minusSeconds(60) : now.plusSeconds(60));
        }
        if (!invalidClaim.equals("tokenId")) {
            claims.id(UUID.randomUUID().toString());
        }
        String token = encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims.build())).getTokenValue();
        if (invalidClaim.equals("signature")) {
            int firstSignatureCharacter = token.lastIndexOf('.') + 1;
            token = token.substring(0, firstSignatureCharacter)
                    + (token.charAt(firstSignatureCharacter) == 'A' ? 'B' : 'A')
                    + token.substring(firstSignatureCharacter + 1);
        }
        mvc.perform(post(LOGOUT).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void shouldRevokeOnlyCurrentTokenUntilExpiryAfterLogout() throws Exception {
        String token = login();
        String otherToken = login();
        var jwt = decoder.decode(token);
        try {
            mvc.perform(post(LOGOUT).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                    .andExpect(status().isOk());
            long remaining = jwt.getExpiresAt().toEpochMilli() - System.currentTimeMillis();
            Long ttl = redis.getExpire(revocationKey(jwt.getId()), TimeUnit.MILLISECONDS);
            assertThat(ttl).isBetween(remaining - 1500, remaining + 1500);
            mvc.perform(post(LOGOUT).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                    .andExpect(status().isUnauthorized());
            mvc.perform(get(ADMIN).header(HttpHeaders.AUTHORIZATION, bearer(otherToken)))
                    .andExpect(status().isForbidden());
        } finally {
            redis.delete(revocationKey(jwt.getId()));
        }
    }

    @Test
    void shouldReturn503WhenRedisCannotReadOrWriteRevocation() throws Exception {
        String token = login();
        var unavailable = new RedisConnectionFailureException("Simulated Redis connection failure");

        doThrow(unavailable).when(redis).hasKey(anyString());
        mvc.perform(post(LOGOUT).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        doCallRealMethod().when(redis).hasKey(anyString());
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> writes = mock(ValueOperations.class);
        doThrow(unavailable).when(writes).set(anyString(), anyString(), any(Duration.class));
        doReturn(writes).when(redis).opsForValue();
        mvc.perform(post(LOGOUT).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(get("/api")).andExpect(status().isOk());
    }

    private void expectUnauthorizedLogin(String body) throws Exception {
        mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid username or password."));
    }

    private String login() throws Exception {
        String body = mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON).content(loginBody()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).path("accessToken").asText();
    }

    private static String loginBody() {
        return """
                {"username":"auth-test","password":"%s"}
                """.formatted(PASSWORD);
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static String revocationKey(String tokenId) {
        return "unified-spring-boot:auth:revoked:" + tokenId;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ProtectedRoutes {

        @Bean
        AdminController adminController() {
            return new AdminController();
        }

    }

    @TestComponent
    @RestController
    static class AdminController {

        @GetMapping(ADMIN)
        @PreAuthorize("hasRole('admin')")
        public String admin() {
            return "ok";
        }

    }

}
