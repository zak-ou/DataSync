package com.datasync.project.controller;

import com.datasync.common.response.PageResponse;
import com.datasync.project.dto.CreateProjectRequest;
import com.datasync.project.dto.ProjectResponse;
import com.datasync.project.dto.UpdateProjectRequest;
import com.datasync.project.service.ProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/projects")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@ApiResponse(responseCode = "401", description = "Missing or invalid platform identity")
@ApiResponse(responseCode = "400", description = "Invalid request")
@ApiResponse(responseCode = "500", description = "Unexpected server error")
public class ProjectController {
    private final ProjectService projects;

    @Operation(summary = "Create a project owned by the current user")
    @ApiResponse(responseCode = "201", description = "Project created, with its URI in Location")
    @PostMapping
    public ResponseEntity<ProjectResponse> create(@Valid @RequestBody CreateProjectRequest request) {
        var project = projects.createProject(request);
        return ResponseEntity.created(URI.create("/api/v1/projects/" + project.id())).body(project);
    }

    @Operation(summary = "List owned projects, newest first", description = "Page starts at 0. Size is 1 to 100.")
    @ApiResponse(responseCode = "200", description = "Page of owned projects")
    @GetMapping
    public PageResponse<ProjectResponse> list(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return projects.getMyProjects(page, size);
    }

    @Operation(summary = "Read a project owned by the current user")
    @ApiResponse(responseCode = "200", description = "Project details")
    @ApiResponse(responseCode = "404", description = "Project absent or inaccessible")
    @GetMapping("/{projectId}")
    public ProjectResponse get(@PathVariable UUID projectId) {
        return projects.getProject(projectId);
    }

    @Operation(summary = "Update project metadata",
            description = "Omitted fields are preserved. A null description clears it. Name cannot be null.")
    @ApiResponse(responseCode = "200", description = "Updated project")
    @ApiResponse(responseCode = "404", description = "Project absent or inaccessible")
    @PatchMapping("/{projectId}")
    public ProjectResponse update(@PathVariable UUID projectId, @Valid @RequestBody UpdateProjectRequest request) {
        return projects.updateProject(projectId, request);
    }
}
