package com.mii.blog.post;

import com.mii.blog.common.error.DomainException;
import org.springframework.http.HttpStatus;

public class InvalidStatusChangeException extends DomainException {

  InvalidStatusChangeException() {
    super(
        HttpStatus.CONFLICT,
        "invalid-status-change",
        "Only a post that was never published can be scheduled, and only for a time to come.");
  }
}
