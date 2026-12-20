package com.mii.blog.common.error;

import org.springframework.http.HttpStatus;

/**
 * Base for business errors. The slug identifies the problem type and the message is shown to the
 * client, so it must not contain secrets.
 */
public abstract class DomainException extends RuntimeException {

  private final HttpStatus status;
  private final String slug;

  protected DomainException(HttpStatus status, String slug, String message) {
    super(message);
    this.status = status;
    this.slug = slug;
  }

  public HttpStatus getStatus() {
    return status;
  }

  public String getSlug() {
    return slug;
  }
}
