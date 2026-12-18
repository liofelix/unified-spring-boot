package com.unified.unifiedspringboot.identity;

import java.util.UUID;

import com.unified.unifiedspringboot.identity.entity.Role;
import com.unified.unifiedspringboot.identity.entity.User;
import com.unified.unifiedspringboot.identity.repository.RoleRepository;
import com.unified.unifiedspringboot.identity.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class IdentityPersistenceTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserRepository users;

    @Autowired
    private RoleRepository roles;

    @Autowired
    private BCryptPasswordEncoder passwords;

    @Test
    void shouldLoadPublishedSystemRolesWithoutFlywayHistory() {
        assertThat(jdbc.queryForList("select code from roles where is_system = 1 order by code", String.class))
                .containsExactly("admin", "user");
        assertThat(jdbc.queryForObject("""
                select exists (
                    select 1 from information_schema.tables
                    where table_schema = current_schema() and table_name = 'flyway_schema_history'
                )
                """, Boolean.class)).isFalse();
        assertThat(roles.findActiveByCode("admin").orElseThrow().isSystem()).isTrue();
    }

    @Test
    void shouldLoadActiveUserAndValidateBcryptThroughLoginProjection() {
        String password = "identity-test-password";
        String hash = passwords.encode(password);
        UUID userId = insertUser("active-user", hash, 0);
        UUID roleId = roles.findActiveByCode("user").orElseThrow().getId();
        jdbc.update("insert into user_roles (user_id, role_id) values (?, ?)", userId, roleId);

        User user = users.findActiveByUsername("active-user").orElseThrow();
        assertThat(user.getId()).isEqualTo(userId);
        assertThat(user.getRoles()).extracting(Role::getCode).containsExactly("user");

        UserRepository.LoginCredentials credentials = users.findActiveLoginCredentials("active-user").orElseThrow();
        assertThat(credentials.getId()).isEqualTo(userId);
        assertThat(credentials.getPasswordHash()).isEqualTo(hash);
        assertThat(passwords.matches(password, credentials.getPasswordHash())).isTrue();
        assertThat(passwords.matches("wrong-password", credentials.getPasswordHash())).isFalse();
    }

    @Test
    void shouldExcludeSoftDeletedUsersAndRolesFromActiveLookups() {
        insertUser("deleted-user", passwords.encode("identity-test-password"), 1);
        jdbc.update("insert into roles (code, name, is_deleted) values ('deleted', 'Deleted role', 1)");

        assertThat(users.findActiveByUsername("deleted-user")).isEmpty();
        assertThat(users.findActiveLoginCredentials("deleted-user")).isEmpty();
        assertThat(roles.findActiveByCode("deleted")).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            23505 | insert into users (username, password, email) select username, password, 'other@example.test' from users
            23505 | insert into users (username, password, email) select 'other-user', password, email from users
            23505 | insert into roles (code, name) values ('user', 'Duplicate role')
            23505 | insert into user_roles (user_id, role_id) select user_id, role_id from user_roles
            23503 | insert into user_roles (user_id, role_id) select gen_random_uuid(), role_id from user_roles
            23503 | insert into user_roles (user_id, role_id) select user_id, gen_random_uuid() from user_roles
            """)
    void shouldEnforceDatabaseConstraints(String sqlState, String statement) {
        UUID userId = insertUser("constraint-user", passwords.encode("identity-test-password"), 0);
        UUID roleId = roles.findActiveByCode("user").orElseThrow().getId();
        jdbc.update("insert into user_roles (user_id, role_id) values (?, ?)", userId, roleId);

        assertThatThrownBy(() -> jdbc.update(statement))
                .isInstanceOf(DataIntegrityViolationException.class)
                .rootCause()
                .hasFieldOrPropertyWithValue("SQLState", sqlState);
    }

    private UUID insertUser(String username, String passwordHash, int deleted) {
        return jdbc.queryForObject("""
                insert into users (username, password, email, is_deleted)
                values (?, ?, ?, ?) returning id
                """, UUID.class, username, passwordHash, username + "@example.test", deleted);
    }

}
