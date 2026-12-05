package com.datasync.document.repository;

import com.datasync.document.entity.Document;
import com.datasync.project.entity.Project;
import com.datasync.support.RepositoryTest;
import com.datasync.user.entity.User;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.OptimisticLockException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Transactional(propagation = Propagation.NOT_SUPPORTED)
class DocumentOptimisticLockingTest extends RepositoryTest {

    @Autowired
    private EntityManagerFactory factory;

    @Autowired
    private PlatformTransactionManager transactions;

    @Test
    void onlyFirstCommitWinsWhenBothWritersReadVersionZero() {
        var tx = new TransactionTemplate(transactions);
        var json = JsonNodeFactory.instance;
        UUID id = tx.execute(status -> fixtures.document(fixtures.collection(fixtures.project()),
                json.objectNode().put("stock", 10)).getId());

        try (EntityManager a = factory.createEntityManager(); EntityManager b = factory.createEntityManager()) {
            a.getTransaction().begin();
            b.getTransaction().begin();
            try {
                Document first = a.find(Document.class, id);
                Document stale = b.find(Document.class, id);
                assertThat(first.getVersion()).isZero();
                assertThat(stale.getVersion()).isZero();
                first.setData(json.objectNode().put("stock", 9));
                a.getTransaction().commit();
                stale.setData(json.objectNode().put("stock", 8));
                assertThatThrownBy(b::flush).isInstanceOf(OptimisticLockException.class);
            } finally {
                if (b.getTransaction().isActive()) {
                    b.getTransaction().rollback();
                }
                if (a.getTransaction().isActive()) {
                    a.getTransaction().rollback();
                }
            }
        }
        tx.executeWithoutResult(status -> {
            Document committed = em.find(Document.class, id);
            assertThat(committed.getVersion()).isOne();
            assertThat(committed.getData().get("stock").intValue()).isEqualTo(9);
        });
    }

    @Test
    void rollsBackAllFlushedRowsAfterFailure() {
        var tx = new TransactionTemplate(transactions);
        String email = UUID.randomUUID() + "@example.invalid";
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            User user = new User("Tester", email, "fixture-hash");
            em.persist(user);
            em.persist(new Project(email, null, user));
            em.flush();
            throw new IllegalStateException("fixture failure after flush");
        })).isInstanceOf(IllegalStateException.class).hasMessage("fixture failure after flush");
        tx.executeWithoutResult(status -> {
            assertThat(em.createQuery("select count(u) from User u where u.email = :email", Long.class)
                    .setParameter("email", email).getSingleResult()).isZero();
            assertThat(em.createQuery("select count(p) from Project p where p.name = :name", Long.class)
                    .setParameter("name", email).getSingleResult()).isZero();
        });
    }
}
