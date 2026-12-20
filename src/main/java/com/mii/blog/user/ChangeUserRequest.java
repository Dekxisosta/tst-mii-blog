package com.mii.blog.user;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;

/** The role is text until checked, so that a wrong one gets a field error. */
record ChangeUserRequest(
    @Pattern(regexp = "USER|AUTHOR|EDITOR|ADMIN", message = "is not a role") String role,
    Boolean enabled) {

  @AssertTrue(message = "give a role, enabled or both")
  boolean isRoleOrEnabled() {
    return role != null || enabled != null;
  }

  Role newRole() {
    return role == null ? null : Role.valueOf(role);
  }
}
