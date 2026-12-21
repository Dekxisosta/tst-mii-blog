package com.mii.blog.post;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface PostSlugHistoryRepository extends JpaRepository<PostSlugHistory, UUID> {

  void deleteByPostIdAndOldSlug(UUID postId, String oldSlug);
}
