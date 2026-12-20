package com.mii.blog.taxonomy;

import com.mii.blog.common.Slugs;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A new or changed category.
 *
 * @param slug {@code null} to build one from the name, or on a change to keep the current one
 */
public record CategoryRequest(
    @NotBlank(message = "must not be blank")
        @Size(max = 100, message = "must be at most 100 characters")
        @Pattern(regexp = "\\P{Cc}*", message = "must not contain control characters")
        String name,
    @Size(max = Slugs.MAX_LENGTH, message = "must be at most 100 characters")
        @Pattern(regexp = Slugs.REGEX, message = "must be a-z and 0-9 words joined by hyphens")
        String slug,
    @Size(max = 500, message = "must be at most 500 characters")
        // PostgreSQL cannot store the NUL character.
        @Pattern(regexp = "[^\\x00]*", message = "must not contain the NUL character")
        String description) {

  public CategoryRequest {
    name = name == null ? null : name.strip();
    description = description == null || description.isBlank() ? null : description.strip();
  }
}
