package com.mii.blog.user;

import com.mii.blog.common.error.DomainException;
import org.springframework.http.HttpStatus;

/** One answer for unknown, used and expired tokens. */
public class InvalidTokenException extends DomainException {

  public InvalidTokenException() {
    super(HttpStatus.BAD_REQUEST, "invalid-token", "The link is not valid or has expired.");
  }
}
