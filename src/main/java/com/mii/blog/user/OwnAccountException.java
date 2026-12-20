package com.mii.blog.user;

import com.mii.blog.common.error.DomainException;
import org.springframework.http.HttpStatus;

public class OwnAccountException extends DomainException {

  OwnAccountException() {
    super(
        HttpStatus.FORBIDDEN,
        "own-account",
        "You cannot change your own role or status. Ask another admin.");
  }
}
