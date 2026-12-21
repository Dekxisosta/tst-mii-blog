package com.mii.blog.admin;

/**
 * What can be recorded. The new value is part of the name, so an entry needs no free text and
 * cannot carry personal data.
 */
public enum AuditAction {
  USER_ROLE_CHANGED_TO_USER("USER"),
  USER_ROLE_CHANGED_TO_AUTHOR("USER"),
  USER_ROLE_CHANGED_TO_EDITOR("USER"),
  USER_ROLE_CHANGED_TO_ADMIN("USER"),
  USER_ACTIVATED("USER"),
  USER_DEACTIVATED("USER"),
  CATEGORY_CREATED("CATEGORY"),
  CATEGORY_UPDATED("CATEGORY"),
  CATEGORY_DELETED("CATEGORY"),
  // Only what an editor or admin does to another author's post.
  POST_UPDATED("POST"),
  POST_STATUS_CHANGED("POST"),
  POST_DELETED("POST"),
  POST_RESTORED("POST");

  private final String targetType;

  AuditAction(String targetType) {
    this.targetType = targetType;
  }

  String targetType() {
    return targetType;
  }
}
