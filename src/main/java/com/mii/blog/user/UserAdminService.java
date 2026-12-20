package com.mii.blog.user;

import com.mii.blog.common.PageResponse;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** User management, for admins only: the API and the web pages both go through here. */
@Service
public class UserAdminService {

  static final int MAX_SIZE = 100;
  private static final int MAX_PAGE = 999_999;

  /** An allow-list: nothing else can be sorted by. */
  static final String SORT = "(username|email|role|enabled|createdAt)(,(asc|desc))?";

  private static final Pattern SORT_PATTERN = Pattern.compile(SORT);

  private final UserRepository users;
  private final UserMapper mapper;

  UserAdminService(UserRepository users, UserMapper mapper) {
    this.users = users;
    this.mapper = mapper;
  }

  /**
   * One page of all accounts.
   *
   * @param page counted from zero
   * @param size 1 to 100
   * @param sort a field, optionally with {@code ,asc} or {@code ,desc}; {@code null} for username
   */
  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  public PageResponse<AdminUser> list(int page, int size, String sort) {
    Matcher order = SORT_PATTERN.matcher(sort == null ? "username" : sort);
    if (page < 0 || page > MAX_PAGE || size < 1 || size > MAX_SIZE || !order.matches()) {
      throw new InvalidPageException();
    }
    Sort.Direction direction =
        "desc".equals(order.group(3)) ? Sort.Direction.DESC : Sort.Direction.ASC;
    // The id breaks ties, so that no account appears on two pages.
    Sort by = Sort.by(direction, order.group(1)).and(Sort.by("id"));
    return PageResponse.of(users.findAll(PageRequest.of(page, size, by)), mapper::toAdminUser);
  }
}
