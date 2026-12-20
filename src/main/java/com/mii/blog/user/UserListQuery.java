package com.mii.blog.user;

import jakarta.validation.constraints.Pattern;

/**
 * The query of the list. Kept as text until checked, so that a bad value gets a field error rather
 * than a conversion message.
 */
record UserListQuery(
    @Pattern(regexp = "\\d{1,6}", message = "must be a number from 0") String page,
    @Pattern(regexp = "100|[1-9]\\d?", message = "must be a number from 1 to 100") String size,
    @Pattern(regexp = UserAdminService.SORT, message = "is not a field that can be sorted by")
        String sort) {

  int pageNumber() {
    return page == null ? 0 : Integer.parseInt(page);
  }

  int pageSize() {
    return size == null ? 20 : Integer.parseInt(size);
  }
}
