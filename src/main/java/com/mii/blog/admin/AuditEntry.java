package com.mii.blog.admin;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Immutable;

// Not a BaseEntity: an entry is never updated.
@Entity
@Immutable
@Table(name = "audit_log")
class AuditEntry {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(nullable = false)
  private UUID actorId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 60)
  private AuditAction action;

  @Column(nullable = false, length = 30)
  private String targetType;

  @Column(nullable = false)
  private UUID targetId;

  @CreationTimestamp
  @Column(nullable = false)
  private Instant createdAt;

  protected AuditEntry() {}

  AuditEntry(UUID actorId, AuditAction action, UUID targetId) {
    this.actorId = actorId;
    this.action = action;
    this.targetType = action.targetType();
    this.targetId = targetId;
  }

  UUID getActorId() {
    return actorId;
  }

  AuditAction getAction() {
    return action;
  }

  String getTargetType() {
    return targetType;
  }

  Instant getCreatedAt() {
    return createdAt;
  }
}
