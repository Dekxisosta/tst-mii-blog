package com.mii.blog.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The whole editable profile, so a missing bio clears it. Line endings are unified because browsers
 * send two characters for each line break, which would count twice against the limit.
 */
public record UpdateProfileRequest(
    @NotBlank(message = "must not be blank")
        @Size(max = 80, message = "must be at most 80 characters")
        @Pattern(regexp = UpdateProfileRequest.TEXT, message = "contains a character not allowed")
        String displayName,
    @Size(max = 500, message = "must be at most 500 characters")
        @Pattern(regexp = UpdateProfileRequest.TEXT, message = "contains a character not allowed")
        String bio) {

  /** PostgreSQL cannot store the NUL character. */
  static final String TEXT = "[^\\x00]*";

  public UpdateProfileRequest {
    displayName = displayName == null ? null : displayName.strip();
    bio = bio == null || bio.isBlank() ? null : bio.replace("\r\n", "\n").strip();
  }
}
