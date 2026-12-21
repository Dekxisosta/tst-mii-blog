package com.mii.blog.post;

import com.mii.blog.common.Slugs;
import com.mii.blog.user.User;
import jakarta.validation.constraints.Pattern;

/** The query of the public list. Filters that match nothing give an empty page. */
record PublicPostQuery(
    @Pattern(regexp = SLUG, message = "is not a slug") String category,
    @Pattern(regexp = SLUG, message = "is not a slug") String tag,
    @Pattern(regexp = "[A-Za-z0-9_-]{3,30}", message = "is not a username") String author,
    @Pattern(regexp = "\\d{1,6}", message = "must be a number from 0") String page,
    @Pattern(regexp = "100|[1-9]\\d?", message = "must be a number from 1 to 100") String size) {

  // Looser than Slugs.REGEX on purpose: one character class cannot exhaust the stack.
  private static final String SLUG = "[a-z0-9-]{1," + Slugs.MAX_LENGTH + "}";

  /** Usernames are stored in one form. */
  String authorName() {
    return author == null ? null : User.normalize(author);
  }

  int pageNumber() {
    return page == null ? 0 : Integer.parseInt(page);
  }

  int pageSize() {
    return size == null ? 20 : Integer.parseInt(size);
  }
}
