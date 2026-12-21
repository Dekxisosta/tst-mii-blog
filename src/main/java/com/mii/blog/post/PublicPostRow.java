package com.mii.blog.post;

import java.time.Instant;
import java.util.UUID;

/** A public post as the database gives it. The id only serves to find its tags. */
public record PublicPostRow(
    UUID id,
    String title,
    String slug,
    String excerpt,
    String authorUsername,
    String authorDisplayName,
    String categoryName,
    String categorySlug,
    Instant publishedAt,
    int readingTimeMinutes,
    long viewCount) {}
