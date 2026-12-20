package com.mii.blog.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The password rules of registration are not repeated, only a bound on the size. */
public record LoginRequest(
    @NotBlank @Size(max = 254) String login, @NotNull @Size(max = 72) String password) {

  @Override
  public String toString() {
    return "LoginRequest[]";
  }
}
