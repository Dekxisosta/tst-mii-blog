package com.mii.blog.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
    @NotNull
        @Pattern(
            regexp = "[A-Za-z0-9_-]{3,30}",
            message = "must be 3 to 30 letters, digits, underscores or hyphens")
        String username,
    @NotBlank @Email @Size(max = 254) String email,
    @NotNull @Password String password) {

  @Override
  public String toString() {
    return "RegisterRequest[]";
  }
}
