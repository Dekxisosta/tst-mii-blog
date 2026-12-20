package com.mii.blog.taxonomy;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;

public interface TagRepository extends JpaRepository<Tag, UUID> {

  List<Tag> findBySlugIn(Collection<String> slugs);

  /**
   * Inserts the tag unless its slug is taken. A second transaction with the same slug waits here
   * until the first one ends, and neither of them fails.
   */
  @Modifying
  @NativeQuery(
      """
      insert into tags (id, name, slug, created_at, updated_at)
      values (:id, :name, :slug, now(), now())
      on conflict (slug) do nothing
      """)
  void insertIfAbsent(UUID id, String name, String slug);
}
