package com.mii.blog.security;

import com.mii.blog.common.error.ApiExceptionHandler;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Adds Retry-After to the problem detail. Ahead of the general handler, which cannot. */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(annotations = RestController.class)
class TooManyRequestsHandler {

  @ExceptionHandler
  ResponseEntity<ProblemDetail> handle(TooManyRequestsException e) {
    return ResponseEntity.status(e.getStatus())
        .header(HttpHeaders.RETRY_AFTER, Long.toString(e.getRetryAfterSeconds()))
        .body(ApiExceptionHandler.problem(e.getStatus(), e.getSlug(), e.getMessage()));
  }
}
