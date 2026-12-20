package com.mii.blog.user;

import com.mii.blog.common.error.DomainException;
import org.springframework.http.HttpStatus;

public class UserNotFoundException extends DomainException {

  UserNotFoundException() {
    super(HttpStatus.NOT_FOUND, "user-not-found", "There is no such user.");
  }
}
