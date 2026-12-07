package com.datasync.project.mapper;

import com.datasync.project.dto.ProjectResponse;
import com.datasync.project.entity.Project;

public final class ProjectMapper {
    private ProjectMapper() {}

    public static ProjectResponse toResponse(Project project) {
        return new ProjectResponse(project.getId(), project.getName(), project.getDescription(),
                project.getOwner().getId(), project.getCreatedAt(), project.getUpdatedAt(), project.getOrganizationId());
    }
}
