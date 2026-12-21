package com.mii.blog.post;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;

interface PostRevisionRepository extends JpaRepository<PostRevision, UUID> {

  /** The latest first, with the editors' names in the same query. */
  @Query(
      """
      select new com.mii.blog.post.RevisionResponse(
          r.id, u.username, r.title, r.contentMd, r.createdAt)
      from PostRevision r join User u on u.id = r.editorId
      where r.postId = :postId
      order by r.sequenceNumber desc
      """)
  List<RevisionResponse> findByPost(UUID postId);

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
