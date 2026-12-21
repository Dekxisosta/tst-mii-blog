package com.mii.blog.post;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.NativeQuery;

public interface PostRepository extends JpaRepository<Post, UUID> {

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
