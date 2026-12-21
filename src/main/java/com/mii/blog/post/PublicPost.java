package com.mii.blog.post;

import java.time.Instant;
import java.util.List;

/** One post as anyone reads it: a {@link PostSummary} with the sanitized HTML. */
public record PublicPost(
    String title,
    String slug,
    String excerpt,
    PostSummary.Author author,
    PostSummary.Link category,
    List<PostSummary.Link> tags,
    Instant publishedAt,
    int readingTimeMinutes,
    long viewCount,
    String contentHtml) {

  static PublicPost of(PostSummary summary, String contentHtml) {
    return new PublicPost(
        summary.title(),
        summary.slug(),
        summary.excerpt(),
        summary.author(),
        summary.category(),
        summary.tags(),
        summary.publishedAt(),
        summary.readingTimeMinutes(),
        summary.viewCount(),
        contentHtml);
  }
}
