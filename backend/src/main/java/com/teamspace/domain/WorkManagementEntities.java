package com.teamspace;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "sprint")
class Sprint {
  @Id private UUID id;
  @Column(name = "organization_id", nullable = false) private UUID organizationId;
  @Column(name = "project_id", nullable = false) private UUID projectId;
  @Column(nullable = false, length = 120) private String name;
  @Column(length = 1000) private String goal;
  @Column(nullable = false, length = 20) private String status = "PLANNED";
  @Column(name = "start_date") private LocalDate startDate;
  @Column(name = "end_date") private LocalDate endDate;
  @Column(name = "created_by", nullable = false) private UUID createdBy;
  @Column(name = "created_at", nullable = false) private Instant createdAt;
  @Column(name = "completed_at") private Instant completedAt;

  protected Sprint() {}

  Sprint(UUID organizationId, UUID projectId, String name, String goal, LocalDate startDate, LocalDate endDate, UUID createdBy) {
    this.id = UUID.randomUUID();
    this.organizationId = organizationId;
    this.projectId = projectId;
    this.name = name.trim();
    this.goal = goal;
    this.status = "PLANNED";
    this.startDate = startDate;
    this.endDate = endDate;
    this.createdBy = createdBy;
    this.createdAt = Instant.now();
  }

  UUID getId() { return id; }
  UUID getOrganizationId() { return organizationId; }
  UUID getProjectId() { return projectId; }
  String getName() { return name; }
  String getGoal() { return goal; }
  String getStatus() { return status; }
  LocalDate getStartDate() { return startDate; }
  LocalDate getEndDate() { return endDate; }
  UUID getCreatedBy() { return createdBy; }
  Instant getCreatedAt() { return createdAt; }
  Instant getCompletedAt() { return completedAt; }

  void start() { this.status = "ACTIVE"; if (this.startDate == null) this.startDate = LocalDate.now(); }
  void complete() { this.status = "COMPLETED"; this.completedAt = Instant.now(); }
}

@Entity
@Table(name = "task_comment")
class TaskComment {
  @Id private UUID id;
  @Column(name = "organization_id", nullable = false) private UUID organizationId;
  @Column(name = "task_id", nullable = false) private UUID taskId;
  @Column(name = "author_id", nullable = false) private UUID authorId;
  @Column(nullable = false, length = 4000) private String body;
  @Column(name = "created_at", nullable = false) private Instant createdAt;
  @Column(name = "updated_at", nullable = false) private Instant updatedAt;

  protected TaskComment() {}

  TaskComment(UUID organizationId, UUID taskId, UUID authorId, String body) {
    this.id = UUID.randomUUID();
    this.organizationId = organizationId;
    this.taskId = taskId;
    this.authorId = authorId;
    this.body = body.trim();
    this.createdAt = Instant.now();
    this.updatedAt = this.createdAt;
  }

  UUID getId() { return id; }
  UUID getOrganizationId() { return organizationId; }
  UUID getTaskId() { return taskId; }
  UUID getAuthorId() { return authorId; }
  String getBody() { return body; }
  Instant getCreatedAt() { return createdAt; }
  Instant getUpdatedAt() { return updatedAt; }
}

@Entity
@Table(name = "activity_log")
class ActivityLog {
  @Id private UUID id;
  @Column(name = "organization_id", nullable = false) private UUID organizationId;
  @Column(name = "project_id", nullable = false) private UUID projectId;
  @Column(name = "task_id") private UUID taskId;
  @Column(name = "actor_id", nullable = false) private UUID actorId;
  @Column(nullable = false, length = 50) private String action;
  @Column(nullable = false, length = 1000) private String details;
  @Column(name = "created_at", nullable = false) private Instant createdAt;

  protected ActivityLog() {}

  ActivityLog(UUID organizationId, UUID projectId, UUID taskId, UUID actorId, String action, String details) {
    this.id = UUID.randomUUID();
    this.organizationId = organizationId;
    this.projectId = projectId;
    this.taskId = taskId;
    this.actorId = actorId;
    this.action = action;
    this.details = details.length() > 1000 ? details.substring(0, 1000) : details;
    this.createdAt = Instant.now();
  }

  UUID getId() { return id; }
  UUID getOrganizationId() { return organizationId; }
  UUID getProjectId() { return projectId; }
  UUID getTaskId() { return taskId; }
  UUID getActorId() { return actorId; }
  String getAction() { return action; }
  String getDetails() { return details; }
  Instant getCreatedAt() { return createdAt; }
}

@Entity
@Table(name = "task_attachment")
class TaskAttachment {
  @Id private UUID id;
  @Column(name = "organization_id", nullable = false) private UUID organizationId;
  @Column(name = "task_id", nullable = false) private UUID taskId;
  @Column(name = "uploaded_by", nullable = false) private UUID uploadedBy;
  @Column(name = "file_name", nullable = false, length = 255) private String fileName;
  @Column(name = "content_type", nullable = false, length = 150) private String contentType;
  @Column(name = "size_bytes", nullable = false) private long sizeBytes;
  @Column(nullable = false) private byte[] data;
  @Column(name = "created_at", nullable = false) private Instant createdAt;

  protected TaskAttachment() {}

  TaskAttachment(UUID organizationId, UUID taskId, UUID uploadedBy, String fileName, String contentType, byte[] data) {
    this.id = UUID.randomUUID();
    this.organizationId = organizationId;
    this.taskId = taskId;
    this.uploadedBy = uploadedBy;
    this.fileName = fileName;
    this.contentType = contentType;
    this.sizeBytes = data.length;
    this.data = data;
    this.createdAt = Instant.now();
  }

  UUID getId() { return id; }
  UUID getOrganizationId() { return organizationId; }
  UUID getTaskId() { return taskId; }
  UUID getUploadedBy() { return uploadedBy; }
  String getFileName() { return fileName; }
  String getContentType() { return contentType; }
  long getSizeBytes() { return sizeBytes; }
  byte[] getData() { return data; }
  Instant getCreatedAt() { return createdAt; }
}

