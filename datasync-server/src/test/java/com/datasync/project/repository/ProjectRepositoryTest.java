package com.datasync.project.repository;

import com.datasync.project.entity.Project;
import com.datasync.support.RepositoryTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;

class ProjectRepositoryTest extends RepositoryTest {

    @Autowired
    private ProjectRepository repository;

    @Test
    void pagesOnlyTheOwnersProjectsInStableOrder() {
        var owner = fixtures.user();
        var other = fixtures.user();
        var alpha = repository.save(new Project("Alpha", null, owner));
        var beta = repository.save(new Project("Beta", null, owner));
        repository.save(new Project("Other A", null, other));
        repository.save(new Project("Other B", null, other));
        reload();
        var request = PageRequest.of(0, 1, Sort.by("name", "id"));
        var first = repository.findAllByOwnerId(owner.getId(), request);
        assertThat(first.getContent()).extracting(Project::getId).containsExactly(alpha.getId());
        assertThat(first.hasNext()).isTrue();
        assertThat(repository.findAllByOwnerId(owner.getId(), request.next()).getContent())
                .extracting(Project::getId).containsExactly(beta.getId());
        assertThat(repository.findByIdAndOwnerId(alpha.getId(), owner.getId()).orElseThrow().getOwner().getId())
                .isEqualTo(owner.getId());
        assertThat(repository.findByIdAndOwnerId(alpha.getId(), other.getId())).isEmpty();
        assertThat(repository.existsByIdAndOwnerId(alpha.getId(), other.getId())).isFalse();
    }
}
