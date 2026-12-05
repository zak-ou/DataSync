package com.datasync.document.repository;

import com.datasync.document.entity.Document;
import com.datasync.support.RepositoryTest;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DocumentRepositoryTest extends RepositoryTest {

    @Autowired
    private DocumentRepository repository;

    @Test
    void roundTripsDifferentJsonObjectsAndScopesPagesAndTombstones() {
        var project = fixtures.project();
        var collection = fixtures.collection(project);
        var other = fixtures.project();
        var otherCollection = fixtures.collection(other);
        fixtures.device(project);
        fixtures.device(other);
        var stock = JsonNodeFactory.instance.objectNode().put("name", "Clavier").put("quantity", 20).put("price", 150);
        var task = JsonNodeFactory.instance.objectNode().put("title", "Inspecter équipement")
                .put("status", "TODO").put("priority", "HIGH");
        var id = UUID.randomUUID();
        var saved = repository.saveAndFlush(new Document(id, collection, stock));
        assertThat(saved.getVersion()).isZero();
        var second = fixtures.document(collection, task);
        var foreign = fixtures.document(otherCollection, task);
        reload();

        var loaded = repository.findByIdAndCollection_IdAndCollection_Project_Id(id, collection.getId(), project.getId())
                .orElseThrow();
        assertThat(loaded.getData()).isEqualTo(stock);
        assertThat(repository.findById(second.getId()).orElseThrow().getData()).isEqualTo(task);
        assertThat(repository.findByIdAndCollection_IdAndCollection_Project_Id(
                foreign.getId(), otherCollection.getId(), project.getId())).isEmpty();
        assertThat(repository.findByIdAndCollection_IdAndCollection_Project_Id(
                id, otherCollection.getId(), project.getId())).isEmpty();

        loaded.setDeleted(true);
        reload();
        assertThat(repository.findById(id).orElseThrow().isDeleted()).isTrue();
        assertThat(repository.findById(id).orElseThrow().getVersion()).isOne();
        var page = PageRequest.of(0, 1, Sort.by(Sort.Order.desc("deleted"), Sort.Order.asc("id")));
        var active = repository.findAllByCollection_IdAndCollection_Project_IdAndDeletedFalse(
                collection.getId(), project.getId(), page);
        assertThat(active.getContent()).extracting(Document::getId).containsExactly(second.getId());
        var all = repository.findAllByCollection_IdAndCollection_Project_Id(collection.getId(), project.getId(), page);
        assertThat(all.getContent()).extracting(Document::getId).containsExactly(id);
        assertThat(all.hasNext()).isTrue();
        assertThat(repository.findAllByCollection_IdAndCollection_Project_Id(
                collection.getId(), project.getId(), page.next()).getContent())
                .extracting(Document::getId).containsExactly(second.getId());
    }

    @Test
    void rejectsScalarJson() {
        var doc = new Document(UUID.randomUUID(), fixtures.collection(fixtures.project()),
                JsonNodeFactory.instance.numberNode(42));
        assertThatThrownBy(() -> repository.saveAndFlush(doc))
                .isInstanceOf(DataIntegrityViolationException.class).hasStackTraceContaining("ck_documents_data_object");
    }
}
