package com.datasync.user.repository;

import com.datasync.support.RepositoryTest;
import com.datasync.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserRepositoryTest extends RepositoryTest {

    @Autowired
    private UserRepository repository;

    @Test
    void readsByCanonicalEmailAndAssignsIdentityAndAuditTimes() {
        User saved = repository.saveAndFlush(new User("Tester", "alice@example.invalid", "fixture-hash"));
        reload();
        User found = repository.findByEmail(" Alice@Example.Invalid ").orElseThrow();
        assertThat(found.getId()).isNotNull().isEqualTo(saved.getId());
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.getUpdatedAt()).isEqualTo(found.getCreatedAt());
        assertThat(repository.existsByEmail("ALICE@example.invalid")).isTrue();
        assertThat(repository.findByEmail("missing@example.invalid")).isEmpty();
        assertThat(repository.existsByEmail("missing@example.invalid")).isFalse();
    }

    @Test
    void databaseRejectsDuplicateEmail() {
        User first = fixtures.user();
        em.flush();
        assertThatThrownBy(() -> repository.saveAndFlush(new User("Second", first.getEmail(), "fixture-hash")))
                .isInstanceOf(DataIntegrityViolationException.class).hasStackTraceContaining("uk_user_email");
    }
}
