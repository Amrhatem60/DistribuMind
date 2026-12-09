package com.distribumind.modules.auth.infrastructure.persistence.repository;

import com.distribumind.modules.auth.domain.model.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmailIgnoreCase(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") UUID id);

    @Query(value = """
            SELECT EXISTS (SELECT 1 FROM warehouse_assignments
                           WHERE user_id = :id AND kind = 'PRIMARY_MANAGER' AND ends_at IS NULL)
            """, nativeQuery = true)
    boolean hasCurrentPrimaryWarehouse(@Param("id") UUID id);
}
