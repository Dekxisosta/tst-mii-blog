package com.mii.blog.post;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "post_slug_history")
class PostSlugHistory {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(nullable = false)
  private UUID postId;

  @Column(nullable = false, length = 100)
  private String oldSlug;

  @CreationTimestamp
  @Column(nullable = false)
  private Instant createdAt;

  protected PostSlugHistory() {}

  PostSlugHistory(UUID postId, String oldSlug) {
    this.postId = postId;
    this.oldSlug = oldSlug;
  }
}
