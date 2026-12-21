package com.mii.blog.post;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;

interface PostRevisionRepository extends JpaRepository<PostRevision, UUID> {

  /** Removes all but the latest revisions of a post. */
  @Modifying(flushAutomatically = true)
  @NativeQuery(
      """
      delete from post_revisions
      where post_id = :postId
        and sequence_number not in (
          select sequence_number from post_revisions
          where post_id = :postId
          order by sequence_number desc
          limit :keep)
      """)
  void prune(UUID postId, int keep);
}
