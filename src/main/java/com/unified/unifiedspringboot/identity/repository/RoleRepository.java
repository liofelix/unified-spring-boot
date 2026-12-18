package com.unified.unifiedspringboot.identity.repository;

import com.unified.unifiedspringboot.identity.entity.Role;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface RoleRepository extends Repository<Role, UUID> {

    @Query("select r from Role r where r.code = :code and r.deleted = 0")
    Optional<Role> findActiveByCode(@Param("code") String code);

}
