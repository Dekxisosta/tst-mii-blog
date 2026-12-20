package com.mii.blog.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
    @NotBlank @Size(max = 100) String token, @NotNull @Password String password) {

  @Override
  public String toString() {
    return "ResetPasswordRequest[]";
  }
}
