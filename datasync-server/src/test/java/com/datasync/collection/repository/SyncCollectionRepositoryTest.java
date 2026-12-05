package com.datasync.collection.repository;

import com.datasync.collection.entity.SyncCollection;
import com.datasync.support.RepositoryTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SyncCollectionRepositoryTest extends RepositoryTest {

    @Autowired
    private SyncCollectionRepository repository;

    @Test
    void namesAndPagesAreLocalToAProject() {
        var a = fixtures.project();
        var b = fixtures.project();
        var products = fixtures.collection(a);
        fixtures.collection(b);
        var orders = repository.save(new SyncCollection("orders", a));
        reload();
        assertThat(repository.findByProjectIdAndName(a.getId(), "products").orElseThrow().getId())
                .isEqualTo(products.getId());
        assertThat(repository.existsByProjectIdAndName(b.getId(), "orders")).isFalse();
        assertThat(repository.findByIdAndProjectId(products.getId(), b.getId())).isEmpty();
        var page = PageRequest.of(0, 1, Sort.by("name", "id"));
        assertThat(repository.findAllByProjectId(a.getId(), page).getContent())
                .extracting(SyncCollection::getId).containsExactly(orders.getId());
        assertThat(repository.findAllByProjectId(a.getId(), page.next()).getContent())
                .extracting(SyncCollection::getId).containsExactly(products.getId());
    }

    @Test
    void rejectsDuplicateNameWithinProject() {
        var project = fixtures.project();
        fixtures.collection(project);
        em.flush();
        assertThatThrownBy(() -> repository.saveAndFlush(new SyncCollection("products", project)))
                .isInstanceOf(DataIntegrityViolationException.class).hasStackTraceContaining("uk_collection_project_name");
    }
}
