package com.teamspace;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "organization_invitation")
class OrganizationInvitation {
  @Id
  private UUID id;

  @Column(name = "organization_id", nullable = false)
  private UUID organizationId;

  @Column(nullable = false, length = 255)
  private String email;

  @Column(nullable = false, length = 30)
  private String role;

  @Column(name = "token_hash", nullable = false, unique = true, length = 64)
  private String tokenHash;

  @Column(nullable = false, length = 20)
  private String status;

  @Column(name = "invited_by", nullable = false)
  private UUID invitedBy;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(name = "accepted_at")
  private Instant acceptedAt;

  @Column(name = "accepted_by")
  private UUID acceptedBy;

  @Column(name = "revoked_at")
  private Instant revokedAt;

  @Column(name = "last_sent_at")
  private Instant lastSentAt;

  protected OrganizationInvitation() {}

  OrganizationInvitation(UUID organizationId, String email, String role, String tokenHash, UUID invitedBy, Instant expiresAt) {
    this.id = UUID.randomUUID();
    this.organizationId = organizationId;
    this.email = email.toLowerCase().trim();
    this.role = role;
    this.tokenHash = tokenHash;
    this.status = "PENDING";
    this.invitedBy = invitedBy;
    this.createdAt = Instant.now();
    this.expiresAt = expiresAt;
  }

  UUID getId() { return id; }
  UUID getOrganizationId() { return organizationId; }
  String getEmail() { return email; }
  String getRole() { return role; }
  String getTokenHash() { return tokenHash; }
  String getStatus() { return status; }
  UUID getInvitedBy() { return invitedBy; }
  Instant getCreatedAt() { return createdAt; }
  Instant getExpiresAt() { return expiresAt; }
  Instant getAcceptedAt() { return acceptedAt; }
  UUID getAcceptedBy() { return acceptedBy; }
  Instant getRevokedAt() { return revokedAt; }
  Instant getLastSentAt() { return lastSentAt; }

  boolean isExpired() {
    return expiresAt.isBefore(Instant.now()) || expiresAt.equals(Instant.now());
  }

  void markAccepted(UUID userId) {
    this.status = "ACCEPTED";
    this.acceptedAt = Instant.now();
    this.acceptedBy = userId;
  }

  void markRevoked() {
    this.status = "REVOKED";
    this.revokedAt = Instant.now();
  }

  void markExpired() {
    if ("PENDING".equals(this.status)) {
      this.status = "EXPIRED";
    }
  }

  void rotateToken(String newTokenHash, Instant newExpiresAt) {
    this.tokenHash = newTokenHash;
    this.expiresAt = newExpiresAt;
    this.status = "PENDING";
  }

  void markSent() {
    this.lastSentAt = Instant.now();
  }
}

