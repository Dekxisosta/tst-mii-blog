package com.mii.blog.post;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** A post in its author's list, without the content. */
public record OwnPostSummary(
    UUID id,
    String authorUsername,
    String title,
    String slug,
    String excerpt,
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
