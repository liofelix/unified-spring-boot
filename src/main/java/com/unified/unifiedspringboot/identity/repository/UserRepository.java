package com.unified.unifiedspringboot.identity.repository;

import com.unified.unifiedspringboot.identity.entity.User;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends Repository<User, UUID> {

    @Query("select u from User u where u.username = :username and u.deleted = 0")
    Optional<User> findActiveByUsername(@Param("username") String username);

    @Query("select u from User u left join fetch u.roles where u.id = :id and u.deleted = 0")
    Optional<User> findActiveWithRolesById(@Param("id") UUID id);

    @Query(value = """
            select id, password as "passwordHash"
            from users
            where username = :username and is_deleted = 0
            """, nativeQuery = true)
    Optional<LoginCredentials> findActiveLoginCredentials(@Param("username") String username);

    interface LoginCredentials {

        UUID getId();

        String getPasswordHash();

    }

}
