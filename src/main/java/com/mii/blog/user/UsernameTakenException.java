package com.mii.blog.user;

import com.mii.blog.common.error.DomainException;
import org.springframework.http.HttpStatus;

public class UsernameTakenException extends DomainException {

  public UsernameTakenException() {
    super(HttpStatus.CONFLICT, "username-taken", "This username is already taken.");
  }
}
