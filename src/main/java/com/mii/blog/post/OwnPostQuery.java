package com.mii.blog.post;

import jakarta.validation.constraints.Pattern;

/**
 * The query of an author's list. Kept as text until checked, so that a bad value gets a field error
 * rather than a conversion message.
 */
record OwnPostQuery(
    @Pattern(
            regexp = "DRAFT|SCHEDULED|PUBLISHED|ARCHIVED",
            message = "must be DRAFT, SCHEDULED, PUBLISHED or ARCHIVED")
        String status,
    @Pattern(regexp = "true|false", message = "must be true or false") String deleted,
    @Pattern(regexp = "\\d{1,6}", message = "must be a number from 0") String page,
    @Pattern(regexp = "100|[1-9]\\d?", message = "must be a number from 1 to 100") String size) {

  PostStatus postStatus() {
    return status == null ? null : PostStatus.valueOf(status);
  }

  boolean onlyDeleted() {
    return "true".equals(deleted);
  }

  int pageNumber() {
    return page == null ? 0 : Integer.parseInt(page);
  }

  int pageSize() {
    return size == null ? 20 : Integer.parseInt(size);
  }
}
