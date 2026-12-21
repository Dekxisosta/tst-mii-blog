package com.mii.blog.post;

import com.mii.blog.admin.AuditAction;
import com.mii.blog.admin.AuditLog;
import com.mii.blog.common.error.InvalidFieldException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Moves a post between its states. Callers validate the request first. */
@Service
public class PostLifecycleService {

  private static final String AUTHOR = "hasRole('AUTHOR') and principal.id == #actorId";

  /** Far beyond any plan, and well within what the database can store. */
  private static final Instant LATEST_PUBLISH_AT = Instant.parse("9999-12-31T00:00:00Z");

  private static final Duration RESTORE_PERIOD = Duration.ofDays(30);

  private final PostRepository posts;
  private final PostAccess access;
  private final PostMapper mapper;
  private final AuditLog audit;
  private final Clock clock;

  PostLifecycleService(
      PostRepository posts, PostAccess access, PostMapper mapper, AuditLog audit, Clock clock) {
    this.posts = posts;
    this.access = access;
    this.mapper = mapper;
    this.audit = audit;
    this.clock = clock;
  }

  /**
   * Publishes, schedules, archives or withdraws a post. A change that changes nothing keeps the
   * version.
   *
   * @throws StaleVersionException when the post is no longer the version the caller saw
   * @throws InvalidStatusChangeException when the post cannot be scheduled like that
   */
  @PreAuthorize(AUTHOR)
  @Transactional
  public PostResponse changeStatus(UUID actorId, UUID id, StatusRequest request) {
    Post post = access.require(actorId, id);
    if (post.getDeletedAt() != null) {
      throw new PostNotFoundException();
    }
    if (request.version() != post.getVersion()) {
      throw new StaleVersionException();
    }

    PostStatus status = PostStatus.valueOf(request.status());
    Instant now = clock.instant();
    Instant publishAt = status == PostStatus.SCHEDULED ? publishAt(post, request, now) : null;
    if (status == post.getStatus() && Objects.equals(publishAt, post.getPublishAt())) {
      return mapper.toResponse(post);
    }

    post.changeStatus(status, publishAt, now);
    try {
      posts.saveAndFlush(post);
    } catch (OptimisticLockingFailureException e) {
      throw new StaleVersionException();
    }
    record(actorId, post, AuditAction.POST_STATUS_CHANGED);
    return mapper.toResponse(post);
  }

  /**
   * Hides the post. It keeps its status and can be restored.
   *
   * @throws PostNotFoundException also when it is deleted already
   */
  @PreAuthorize(AUTHOR)
  @Transactional
  public void delete(UUID actorId, UUID id) {
    Post post = access.require(actorId, id);
    if (posts.softDelete(id, clock.instant()) == 0) {
      throw new PostNotFoundException();
    }
    record(actorId, post, AuditAction.POST_DELETED);
  }

  /**
   * Brings a deleted post back with the status it had. A post that is not deleted is left as it is.
   *
   * @throws RestoreExpiredException when it was deleted more than 30 days ago
   */
  @PreAuthorize(AUTHOR)
  @Transactional
  public PostResponse restore(UUID actorId, UUID id) {
    Post post = access.require(actorId, id);
    if (post.getDeletedAt() == null) {
      return mapper.toResponse(post);
    }
    Instant now = clock.instant();
    Instant limit = now.minus(RESTORE_PERIOD);
    if (post.getDeletedAt().isBefore(limit)) {
      throw new RestoreExpiredException();
    }
    if (posts.restore(id, limit, now) == 1) {
      record(actorId, post, AuditAction.POST_RESTORED);
    }
    return mapper.toResponse(posts.findById(id).orElseThrow(PostNotFoundException::new));
  }

  private static Instant publishAt(Post post, StatusRequest request, Instant now) {
    Instant publishAt = request.publishAt();
    if (post.getPublishedAt() != null || publishAt == null || !publishAt.isAfter(now)) {
      throw new InvalidStatusChangeException();
    }
    if (publishAt.isAfter(LATEST_PUBLISH_AT)) {
      throw new InvalidFieldException("publishAt", "is too far in the future");
    }
    // As precise as the database keeps it.
    return publishAt.truncatedTo(ChronoUnit.MICROS);
  }

  /** Only what an editor or admin does to another author's post is recorded. */
  private void record(UUID actorId, Post post, AuditAction action) {
    if (!post.getAuthor().getId().equals(actorId)) {
      audit.record(actorId, action, post.getId());
    }
  }
}
