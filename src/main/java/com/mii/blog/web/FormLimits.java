package com.mii.blog.web;

import com.mii.blog.security.TooManyRequestsException;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.validation.BindingResult;

/** Shows a rate limit on the form that ran into it. */
final class FormLimits {

  private FormLimits() {}

  /** The caller returns the form's view; this sets the status, the header and the message. */
  static void reject(
      TooManyRequestsException e, BindingResult errors, HttpServletResponse response) {
    response.setStatus(e.getStatus().value());
    response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(e.getRetryAfterSeconds()));
    errors.reject(e.getSlug(), "Too many attempts. Wait a while, then try again.");
  }
}
