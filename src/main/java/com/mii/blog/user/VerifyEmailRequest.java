package com.mii.blog.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VerifyEmailRequest(@NotBlank @Size(max = 100) String token) {

  @Override
  public String toString() {
    return "VerifyEmailRequest[]";
  }
}
