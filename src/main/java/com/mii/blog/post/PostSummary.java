package com.mii.blog.post;

import java.time.Instant;
import java.util.List;

/** A post as anyone sees it in a list: no ids, no Markdown, nothing about the author's account. */
public record PostSummary(
    String title,
    String slug,
    String excerpt,
    Author author,
    Link category,
    List<Link> tags,
    Instant publishedAt,
    int readingTimeMinutes,
    long viewCount) {

  public record Author(String username, String displayName) {}

  /** A category or tag. */
  public record Link(String name, String slug) {}

  static PostSummary of(PublicPostRow row, List<Link> tags) {
    return new PostSummary(
        row.title(),
        row.slug(),
        row.excerpt(),
        new Author(row.authorUsername(), row.authorDisplayName()),
        new Link(row.categoryName(), row.categorySlug()),
        tags,
        row.publishedAt(),
        row.readingTimeMinutes(),
        row.viewCount());
  }
}
