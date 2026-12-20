package com.mii.blog.user;

import java.util.UUID;

/** Published inside the transaction that creates the token; the mail goes out after it commits. */
record PasswordResetMailRequested(UUID userId, String email, String token) {

  @Override
  public String toString() {
    return "PasswordResetMailRequested[userId=" + userId + "]";
  }
}
