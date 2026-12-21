package com.mii.blog.post;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface PostRevisionRepository extends JpaRepository<PostRevision, UUID> {}
