package com.mii.blog.security;

import java.time.Duration;
import org.springframework.security.authentication.LockedException;

class AccountLockedException extends LockedException {

  private final Duration retryAfter;

  AccountLockedException(Duration retryAfter) {
    super("Too many failed attempts");
    this.retryAfter = retryAfter;
  }

  Duration getRetryAfter() {
    return retryAfter;
  }
}
