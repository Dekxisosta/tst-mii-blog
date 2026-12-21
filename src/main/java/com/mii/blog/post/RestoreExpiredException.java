package com.mii.blog.post;

import com.mii.blog.common.error.DomainException;
import org.springframework.http.HttpStatus;

public class RestoreExpiredException extends DomainException {

  RestoreExpiredException() {
    super(
        HttpStatus.CONFLICT, "restore-expired", "A deleted post can be restored for 30 days only.");
  }
}
