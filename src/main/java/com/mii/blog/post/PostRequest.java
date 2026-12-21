package com.mii.blog.post;

import com.mii.blog.common.Slugs;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * A new or changed post. It has no author, status or HTML: a client cannot set them.
 *
 * @param slug {@code null} to build one from the title, or on a change to keep the current one
 * @param tags names, checked one by one by the tag service
 * @param version the version that was edited; only for a change
 */
public record PostRequest(
    @NotBlank(message = "must not be blank")
        @Size(max = 200, message = "must be at most 200 characters")
        @Pattern(regexp = "\\P{Cc}*", message = "must not contain control characters")
        String title,
    // PostgreSQL cannot store the NUL character.
    @NotNull(message = "is required")
        @Size(max = 100_000, message = "must be at most 100000 characters")
        @Pattern(regexp = "[^\\x00]*", message = "must not contain the NUL character")
        String contentMd,
    @Size(max = 500, message = "must be at most 500 characters")
        @Pattern(regexp = "[^\\x00]*", message = "must not contain the NUL character")
        String excerpt,
    @NotNull(message = "is required") UUID categoryId,
    // Repeated names count as one tag, so the list itself is bounded too.
    @Size(max = 100, message = "has too many entries") List<String> tags,
    @Size(max = Slugs.MAX_LENGTH, message = "must be at most 100 characters")
        @Pattern(regexp = Slugs.REGEX, message = "must be a-z and 0-9 words joined by hyphens")
        String slug,
    @PositiveOrZero(message = "must not be negative") Long version) {

  public PostRequest {
    title = title == null ? null : title.strip();
    excerpt = excerpt == null || excerpt.isBlank() ? null : excerpt.strip();
  }
}
