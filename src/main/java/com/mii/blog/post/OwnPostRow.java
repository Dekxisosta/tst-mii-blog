package com.mii.blog.post;

import java.time.Instant;
import java.util.UUID;

/** A line of the list as the database gives it: no content, and the tags still missing. */
public record OwnPostRow(
    UUID id,
    String authorUsername,
    String title,
    String slug,
    String excerpt,
    UUID categoryId,
    PostStatus status,
    Instant publishAt,
    Instant publishedAt,
    Instant deletedAt,
    long version,
    int readingTimeMinutes,
    long viewCount,
    Instant createdAt,
    Instant updatedAt) {}
