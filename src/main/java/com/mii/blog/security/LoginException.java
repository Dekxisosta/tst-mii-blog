package com.mii.blog.security;

import com.mii.blog.common.error.DomainException;
import org.springframework.http.HttpStatus;

public class LoginException extends DomainException {

  private LoginException(HttpStatus status, String slug, String message) {
    super(status, slug, message);
  }

  static LoginException invalidCredentials() {
    return new LoginException(
        HttpStatus.UNAUTHORIZED, "invalid-credentials", "Wrong login or password.");
  }

  static LoginException emailNotVerified() {
    return new LoginException(
        HttpStatus.FORBIDDEN, "email-not-verified", "Verify your email address first.");
  }

  static LoginException accountDisabled() {
    return new LoginException(
        HttpStatus.FORBIDDEN, "account-disabled", "This account is deactivated.");
  }
}
