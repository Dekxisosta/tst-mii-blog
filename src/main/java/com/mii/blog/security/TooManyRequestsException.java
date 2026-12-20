package com.mii.blog.security;

import com.mii.blog.common.error.DomainException;
import java.time.Duration;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** A 429 that says when to come back. */
// The annotation covers a web controller that does not catch it.
@ResponseStatus(HttpStatus.TOO_MANY_REQUESTS)
public class TooManyRequestsException extends DomainException {

  private final Duration retryAfter;

  private TooManyRequestsException(String slug, String message, Duration retryAfter) {
    super(HttpStatus.TOO_MANY_REQUESTS, slug, message);
    this.retryAfter = retryAfter;
  }

  static TooManyRequestsException rateLimited(Duration retryAfter) {
    return new TooManyRequestsException(
        "rate-limited", "Too many requests. Try again later.", retryAfter);
  }

  static TooManyRequestsException accountLocked(Duration retryAfter) {
    return new TooManyRequestsException(
        "account-locked", "Too many failed sign-ins. Try again later.", retryAfter);
  }

  /** Whole seconds, rounded up and at least one, as the Retry-After header wants them. */
  public long getRetryAfterSeconds() {
    return seconds(retryAfter);
  }

  static long seconds(Duration wait) {
    return Math.max(1, wait.plusNanos(999_999_999).toSeconds());
  }
}
