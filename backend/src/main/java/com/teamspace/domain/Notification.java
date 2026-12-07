package com.teamspace;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notification")
class Notification {
  @Id
  private UUID id;

  @Column(name = "organization_id", nullable = false)
  private UUID organizationId;

  @Column(name = "user_id", nullable = false)
  private UUID userId;

  @Column(nullable = false, length = 40)
  private String type;

  @Column(nullable = false, length = 200)
  private String title;

  @Column(nullable = false, length = 1000)
  private String body;

  @Column(length = 300)
  private String link;

  @Column(name = "entity_id")
  private UUID entityId;

  @Column(name = "is_read", nullable = false)
  private boolean read;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "read_at")
  private Instant readAt;

  protected Notification() {}

  Notification(UUID organizationId, UUID userId, String type, String title, String body, String link, UUID entityId) {
    this.id = UUID.randomUUID();
    this.organizationId = organizationId;
    this.userId = userId;
    this.type = type;
    this.title = title;
    this.body = body;
    this.link = link;
    this.entityId = entityId;
    this.read = false;
    this.createdAt = Instant.now();
  }

  UUID getId() { return id; }
  UUID getOrganizationId() { return organizationId; }
  UUID getUserId() { return userId; }
  String getType() { return type; }
  String getTitle() { return title; }
  String getBody() { return body; }
  String getLink() { return link; }
  UUID getEntityId() { return entityId; }
  boolean isRead() { return read; }
  Instant getCreatedAt() { return createdAt; }
  Instant getReadAt() { return readAt; }

  void markRead() {
    if (!this.read) {
      this.read = true;
      this.readAt = Instant.now();
    }
  }
}

