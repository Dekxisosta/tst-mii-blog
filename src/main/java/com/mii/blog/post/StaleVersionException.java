package com.mii.blog.post;

import com.mii.blog.common.error.DomainException;
import org.springframework.http.HttpStatus;

public class StaleVersionException extends DomainException {

  StaleVersionException() {
    super(
        HttpStatus.CONFLICT,
        "stale-version",
        "The post was changed in the meantime. Load it again and redo the change.");
  }
}
