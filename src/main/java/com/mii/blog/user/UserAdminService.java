package com.mii.blog.user;

import com.mii.blog.admin.AuditAction;
import com.mii.blog.admin.AuditLog;
import com.mii.blog.common.PageResponse;
import com.mii.blog.security.TokenService;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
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
  private final TokenService signIns;
  private final AuditLog audit;

  UserAdminService(UserRepository users, UserMapper mapper, TokenService signIns, AuditLog audit) {
    this.users = users;
    this.mapper = mapper;
    this.signIns = signIns;
    this.audit = audit;
  }

  /**
   * Changes the role, the status or both of another account and records what changed.
   *
   * @param actorId the signed-in admin; anyone else's id is refused
   * @param role the new role, or {@code null} to keep it
   * @param enabled the new status, or {@code null} to keep it
   */
  @PreAuthorize("hasRole('ADMIN') and principal.id == #actorId")
  @Transactional
  public AdminUser change(UUID actorId, UUID userId, Role role, Boolean enabled) {
    if (actorId.equals(userId)) {
      throw new OwnAccountException();
    }
    User user = lockBoth(actorId, userId);
    if (role != null && role != user.getRole()) {
      user.setRole(role);
      audit.record(actorId, roleChange(role), userId);
    }
    if (enabled != null && enabled != user.isEnabled()) {
      user.setEnabled(enabled);
      audit.record(
          actorId, enabled ? AuditAction.USER_ACTIVATED : AuditAction.USER_DEACTIVATED, userId);
      if (!enabled) {
        // So that activating the account again brings no old session back.
        user.endSignIns();
        signIns.revokeAll(userId);
      }
    }
    users.flush();
    return mapper.toAdminUser(user);
  }

  /**
   * Locks both rows, always in the same order, and checks the actor again. Of two admins who change
   * each other at the same moment, the second one then finds that it is no admin any more. So the
   * one who makes a change is always an admin who stays one.
   */
  private User lockBoth(UUID actorId, UUID userId) {
    boolean actorFirst = actorId.compareTo(userId) < 0;
    Optional<User> first = users.lockById(actorFirst ? actorId : userId);
    Optional<User> second = users.lockById(actorFirst ? userId : actorId);
    Optional<User> actor = actorFirst ? first : second;
    if (actor.filter(a -> a.isEnabled() && a.getRole() == Role.ADMIN).isEmpty()) {
      throw new AccessDeniedException("No longer an admin");
    }
    return (actorFirst ? second : first).orElseThrow(UserNotFoundException::new);
  }

  private static AuditAction roleChange(Role role) {
    return switch (role) {
      case USER -> AuditAction.USER_ROLE_CHANGED_TO_USER;
      case AUTHOR -> AuditAction.USER_ROLE_CHANGED_TO_AUTHOR;
      case EDITOR -> AuditAction.USER_ROLE_CHANGED_TO_EDITOR;
      case ADMIN -> AuditAction.USER_ROLE_CHANGED_TO_ADMIN;
    };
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
