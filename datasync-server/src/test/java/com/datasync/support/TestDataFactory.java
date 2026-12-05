package com.datasync.support;

import com.datasync.collection.entity.SyncCollection;
import com.datasync.device.entity.Device;
import com.datasync.device.enums.DevicePlatform;
import com.datasync.document.entity.Document;
import com.datasync.project.entity.Project;
import com.datasync.user.entity.User;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.EntityManager;
import java.util.UUID;

public class TestDataFactory {

    private final EntityManager em;

    public TestDataFactory(EntityManager em) {
        this.em = em;
    }

    public User user() {
        User user = new User("Tester", UUID.randomUUID() + "@example.invalid", "fixture-hash");
        em.persist(user);
        return user;
    }

    public Project project() {
        Project project = new Project("Inventory", null, user());
        em.persist(project);
        return project;
    }

    public Device device(Project project) {
        Device device = new Device("Scanner", DevicePlatform.ANDROID, project, project.getOwner());
        em.persist(device);
        return device;
    }

    public SyncCollection collection(Project project) {
        SyncCollection collection = new SyncCollection("products", project);
        em.persist(collection);
        return collection;
    }

    public Document document(SyncCollection collection, JsonNode data) {
        Document document = new Document(UUID.randomUUID(), collection, data);
        em.persist(document);
        return document;
    }
}
