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

/** The title and Markdown of a post as someone saved them. Never changed afterwards. */
// Not a BaseEntity: an entry is never updated.
@Entity
@Immutable
@Table(name = "post_revisions")
class PostRevision {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  // Given by the database, and only read by queries.
  @Column(insertable = false, updatable = false)
  private Long sequenceNumber;

  @Column(nullable = false)
  private UUID postId;

  @Column(nullable = false)
  private UUID editorId;

  @Column(nullable = false, length = 200)
  private String title;

  @Column(nullable = false)
  private String contentMd;

  @CreationTimestamp
  @Column(nullable = false)
  private Instant createdAt;

  protected PostRevision() {}

  PostRevision(UUID postId, UUID editorId, String title, String contentMd) {
    this.postId = postId;
    this.editorId = editorId;
    this.title = title;
    this.contentMd = contentMd;
  }
}
