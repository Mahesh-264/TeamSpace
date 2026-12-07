package com.teamspace;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
class WorkManagementController {

  private final WorkManagementService service;
  private final TenantService tenant;

  WorkManagementController(WorkManagementService service, TenantService tenant) {
    this.service = service;
    this.tenant = tenant;
  }

  record CreateSprint(@NotBlank @Size(max = 120) String name, @Size(max = 1000) String goal, LocalDate startDate, LocalDate endDate) {}
  record CompleteSprint(UUID moveIncompleteToSprintId) {}
  record CreateComment(@NotBlank @Size(max = 4000) String body) {}

  @GetMapping("/api/projects/{projectId}/sprints")
  List<Map<String, Object>> listSprints(Authentication a, @RequestHeader("X-Organization-Id") String h, @PathVariable UUID projectId) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    return service.listSprints(projectId, o);
  }

  @PostMapping("/api/projects/{projectId}/sprints")
  @ResponseStatus(HttpStatus.CREATED)
  Map<String, Object> createSprint(
      Authentication a,
      @RequestHeader("X-Organization-Id") String h,
      @PathVariable UUID projectId,
      @Valid @RequestBody CreateSprint req) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    tenant.requireRole(u, o, Set.of("OWNER", "ADMIN", "PROJECT_MANAGER"));
    return service.createSprint(projectId, o, u, req.name(), req.goal(), req.startDate(), req.endDate());
  }

  @PostMapping("/api/sprints/{sprintId}/start")
  Map<String, Object> startSprint(Authentication a, @RequestHeader("X-Organization-Id") String h, @PathVariable UUID sprintId) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    tenant.requireRole(u, o, Set.of("OWNER", "ADMIN", "PROJECT_MANAGER"));
    return service.startSprint(sprintId, o, u);
  }

  @PostMapping("/api/sprints/{sprintId}/complete")
  Map<String, Object> completeSprint(
      Authentication a,
      @RequestHeader("X-Organization-Id") String h,
      @PathVariable UUID sprintId,
      @RequestBody(required = false) CompleteSprint req) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    tenant.requireRole(u, o, Set.of("OWNER", "ADMIN", "PROJECT_MANAGER"));
    return service.completeSprint(sprintId, o, u, req == null ? null : req.moveIncompleteToSprintId());
  }

  @DeleteMapping("/api/sprints/{sprintId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void deleteSprint(Authentication a, @RequestHeader("X-Organization-Id") String h, @PathVariable UUID sprintId) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    tenant.requireRole(u, o, Set.of("OWNER", "ADMIN", "PROJECT_MANAGER"));
    service.deleteSprint(sprintId, o, u);
  }

  @GetMapping("/api/tasks/{taskId}/comments")
  List<Map<String, Object>> listComments(Authentication a, @RequestHeader("X-Organization-Id") String h, @PathVariable UUID taskId) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    return service.listComments(taskId, o);
  }

  @PostMapping("/api/tasks/{taskId}/comments")
  @ResponseStatus(HttpStatus.CREATED)
  Map<String, Object> addComment(
      Authentication a,
      @RequestHeader("X-Organization-Id") String h,
      @PathVariable UUID taskId,
      @Valid @RequestBody CreateComment req) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    tenant.requireCanEditWork(u, o);
    return service.addComment(taskId, o, u, req.body());
  }

  @DeleteMapping("/api/comments/{commentId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void deleteComment(Authentication a, @RequestHeader("X-Organization-Id") String h, @PathVariable UUID commentId) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    tenant.requireCanEditWork(u, o);
    service.deleteComment(commentId, o, u);
  }

  @GetMapping("/api/tasks/{taskId}/activity")
  List<Map<String, Object>> taskActivity(Authentication a, @RequestHeader("X-Organization-Id") String h, @PathVariable UUID taskId) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    return service.taskActivity(taskId, o);
  }

  @GetMapping("/api/projects/{projectId}/activity")
  List<Map<String, Object>> projectActivity(Authentication a, @RequestHeader("X-Organization-Id") String h, @PathVariable UUID projectId) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    return service.projectActivity(projectId, o);
  }

  @GetMapping("/api/tasks/{taskId}/attachments")
  List<Map<String, Object>> listAttachments(Authentication a, @RequestHeader("X-Organization-Id") String h, @PathVariable UUID taskId) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    return service.listAttachments(taskId, o);
  }

  @PostMapping(value = "/api/tasks/{taskId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  Map<String, Object> uploadAttachment(
      Authentication a,
      @RequestHeader("X-Organization-Id") String h,
      @PathVariable UUID taskId,
      @RequestParam("file") MultipartFile file) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    tenant.requireCanEditWork(u, o);
    return service.uploadAttachment(taskId, o, u, file);
  }

  @GetMapping("/api/attachments/{attachmentId}/download")
  ResponseEntity<byte[]> downloadAttachment(
      Authentication a,
      @RequestHeader("X-Organization-Id") String h,
      @PathVariable UUID attachmentId) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    TaskAttachment att = service.getAttachmentForDownload(attachmentId, o);
    MediaType mediaType;
    try {
      mediaType = MediaType.parseMediaType(att.getContentType());
    } catch (Exception ex) {
      mediaType = MediaType.APPLICATION_OCTET_STREAM;
    }
    return ResponseEntity.ok()
        .contentType(mediaType)
        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(att.getFileName()).build().toString())
        .header("X-Content-Type-Options", "nosniff")
        .body(att.getData());
  }

  @DeleteMapping("/api/attachments/{attachmentId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void deleteAttachment(Authentication a, @RequestHeader("X-Organization-Id") String h, @PathVariable UUID attachmentId) {
    UUID u = (UUID) a.getPrincipal(), o = tenant.require(u, h);
    tenant.requireCanEditWork(u, o);
    service.deleteAttachment(attachmentId, o, u);
  }
}

