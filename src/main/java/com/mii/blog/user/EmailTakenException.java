package com.mii.blog.user;

import com.mii.blog.common.error.DomainException;
import org.springframework.http.HttpStatus;

public class EmailTakenException extends DomainException {

  public EmailTakenException() {
    super(HttpStatus.CONFLICT, "email-taken", "An account with this email already exists.");
  }
}
