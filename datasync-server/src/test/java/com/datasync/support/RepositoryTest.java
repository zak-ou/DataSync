package com.datasync.support;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestConfiguration.class)
public abstract class RepositoryTest {

    @Autowired
    protected EntityManager em;
    protected TestDataFactory fixtures;

    @BeforeEach
    void prepareFixtures() {
        fixtures = new TestDataFactory(em);
    }

    protected void reload() {
        em.flush();
        em.clear();
    }
}
