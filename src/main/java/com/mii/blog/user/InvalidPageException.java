package com.mii.blog.user;

import com.mii.blog.common.error.DomainException;
import org.springframework.http.HttpStatus;

/** For callers of the service; the API rejects the same values field by field before. */
public class InvalidPageException extends DomainException {

  InvalidPageException() {
    super(HttpStatus.BAD_REQUEST, "validation", "The page, size or sort is not valid.");
  }
}
