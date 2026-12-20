package com.mii.blog.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RefreshRequest(@NotBlank @Size(max = 100) String refreshToken) {

  @Override
  public String toString() {
    return "RefreshRequest[]";
  }
}
