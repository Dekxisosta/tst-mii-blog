package com.mii.blog.post;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** A post as its author or an editor sees it. */
public record PostResponse(
    UUID id,
    String authorUsername,
    String title,
    String slug,
    String excerpt,
    String contentMd,
    String contentHtml,
    UUID categoryId,
    List<String> tags,
    PostStatus status,
    Instant publishAt,
    Instant publishedAt,
    Instant deletedAt,
    long version,
    int readingTimeMinutes,
    long viewCount,
    Instant createdAt,
    Instant updatedAt) {}
