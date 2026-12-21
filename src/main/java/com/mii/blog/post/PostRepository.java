package com.mii.blog.post;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;

public interface PostRepository extends JpaRepository<Post, UUID> {

  /** One author's posts without their content. */
  @Query(
      value =
          """
          select new com.mii.blog.post.OwnPostRow(
              p.id, a.username, p.title, p.slug, p.excerpt, p.category.id, p.status, p.publishAt,
              p.publishedAt, p.deletedAt, p.version, p.readingTimeMinutes, p.viewCount,
              p.createdAt, p.updatedAt)
          from Post p join p.author a
          where a.id = :authorId
            and (:status is null or p.status = :status)
            and ((:deleted = true and p.deletedAt is not null)
              or (:deleted = false and p.deletedAt is null))
          """,
      countQuery =
          """
          select count(p) from Post p
          where p.author.id = :authorId
            and (:status is null or p.status = :status)
            and ((:deleted = true and p.deletedAt is not null)
              or (:deleted = false and p.deletedAt is null))
          """)
  Page<OwnPostRow> findOwn(UUID authorId, PostStatus status, boolean deleted, Pageable page);

  /** Published and not deleted, like every query for the public. */
  @Query(
      value =
          """
          select new com.mii.blog.post.PublicPostRow(
              p.id, p.title, p.slug, p.excerpt, a.username, a.displayName, c.name, c.slug,
              p.publishedAt, p.readingTimeMinutes, p.viewCount)
          from Post p join p.author a join p.category c
          where p.status = com.mii.blog.post.PostStatus.PUBLISHED and p.deletedAt is null
            and (:category is null or c.slug = :category)
            and (:author is null or a.username = :author)
            and (:tag is null or exists (select 1 from p.tags t where t.slug = :tag))
          """,
      countQuery =
          """
          select count(p) from Post p join p.author a join p.category c
          where p.status = com.mii.blog.post.PostStatus.PUBLISHED and p.deletedAt is null
            and (:category is null or c.slug = :category)
            and (:author is null or a.username = :author)
            and (:tag is null or exists (select 1 from p.tags t where t.slug = :tag))
          """)
  Page<PublicPostRow> findPublic(String category, String tag, String author, Pageable page);

  /**
   * Adds a view to the public post with the slug, leaving the version and the time of change alone.
   * Returns how many posts that was: none or one.
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update Post p set p.viewCount = p.viewCount + 1
      where p.slug = :slug
        and p.status = com.mii.blog.post.PostStatus.PUBLISHED and p.deletedAt is null
      """)
  int countView(String slug);

  @Query(
      """
      select new com.mii.blog.post.PublicPostRow(
          p.id, p.title, p.slug, p.excerpt, a.username, a.displayName, c.name, c.slug,
          p.publishedAt, p.readingTimeMinutes, p.viewCount)
      from Post p join p.author a join p.category c
      where p.slug = :slug
        and p.status = com.mii.blog.post.PostStatus.PUBLISHED and p.deletedAt is null
      """)
  Optional<PublicPostRow> findPublicBySlug(String slug);

  /** The current slug of the public post that had this one before. */
  @Query(
      """
      select p.slug from Post p, PostSlugHistory h
      where h.postId = p.id and h.oldSlug = :oldSlug
        and p.status = com.mii.blog.post.PostStatus.PUBLISHED and p.deletedAt is null
      """)
  Optional<String> findPublicSlugByOldSlug(String oldSlug);

  @Query("select p.contentHtml from Post p where p.id = :id")
  String findContentHtml(UUID id);

  @Query(
      """
      select new com.mii.blog.post.PublicPostTag(p.id, t.name, t.slug)
      from Post p join p.tags t
      where p.id in :postIds
      order by lower(t.name)
      """)
  List<PublicPostTag> findPublicTags(Collection<UUID> postIds);

  /** The tags of public posts, counting only those. */
  @Query(
      """
      select new com.mii.blog.post.TagCount(t.name, t.slug, count(p))
      from Post p join p.tags t
      where p.status = com.mii.blog.post.PostStatus.PUBLISHED and p.deletedAt is null
      group by t.id, t.name, t.slug
      order by lower(t.name), t.slug
      """)
  List<TagCount> countPublicTags();

  /**
   * Publishes every post that is due and not deleted. The version goes up, so that an edit made
   * with the post as it was is refused.
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update Post p
      set p.status = com.mii.blog.post.PostStatus.PUBLISHED,
          p.publishedAt = coalesce(p.publishedAt, :now), p.publishAt = null,
          p.version = p.version + 1, p.updatedAt = :now
      where p.status = com.mii.blog.post.PostStatus.SCHEDULED
        and p.publishAt <= :now and p.deletedAt is null
      """)
  int publishDue(Instant now);

  /** Marks the post deleted, unless it is already. Returns how many rows changed. */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update Post p
      set p.deletedAt = :now, p.version = p.version + 1, p.updatedAt = :now
      where p.id = :id and p.deletedAt is null
      """)
  int softDelete(UUID id, Instant now);

  /** Brings the post back, if it was deleted at or after the limit. */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update Post p
      set p.deletedAt = null, p.version = p.version + 1, p.updatedAt = :now
      where p.id = :id and p.deletedAt >= :limit
      """)
  int restore(UUID id, Instant limit, Instant now);

  @Query(
      """
      select new com.mii.blog.post.PostTagName(p.id, t.name)
      from Post p join p.tags t
      where p.id in :postIds
      order by lower(t.name)
      """)
  List<PostTagName> findTagNames(Collection<UUID> postIds);

  /**
   * Waits for every other transaction that is giving out a slug, until this one ends. A slug is
   * taken by a row in one of two tables, which no unique index can watch together.
   */
  @NativeQuery("select 1 from (select pg_advisory_xact_lock(hashtext('mii.post.slug'))) as locked")
  int lockSlugs();

  /** Whether another post has the slug now or had it before, deleted posts included. */
  @NativeQuery(
      """
      select exists (select 1 from posts where slug = :slug and id <> :postId)
          or exists (select 1 from post_slug_history where old_slug = :slug and post_id <> :postId)
      """)
  boolean isSlugTaken(String slug, UUID postId);

  /** The current and old slugs that begin with a stem. A stem is a slug, so has no wildcards. */
  @NativeQuery(
      """
      select slug from posts where slug like concat(:stem, '%')
      union
      select old_slug from post_slug_history where old_slug like concat(:stem, '%')
      """)
  List<String> slugsStartingWith(String stem);
}
