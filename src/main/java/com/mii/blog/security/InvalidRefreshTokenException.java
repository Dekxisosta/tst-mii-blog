package com.mii.blog.security;

import com.mii.blog.common.error.DomainException;
import org.springframework.http.HttpStatus;

/** One answer for unknown, expired, revoked and reused tokens. */
public class InvalidRefreshTokenException extends DomainException {

  public InvalidRefreshTokenException() {
    super(HttpStatus.UNAUTHORIZED, "invalid-refresh-token", "Sign in again.");
  }
}
