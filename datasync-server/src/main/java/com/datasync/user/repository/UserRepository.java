package com.datasync.user.repository;

import com.datasync.user.entity.User;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, UUID> {

    @Query("select u from User u where u.email = lower(trim(both from :email))")
    Optional<User> findByEmail(String email);

    @Query("select (count(u) > 0) from User u where u.email = lower(trim(both from :email))")
    boolean existsByEmail(String email);
}
