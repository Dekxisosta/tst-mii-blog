package com.mii.blog.common.web;

import java.util.UUID;
import java.util.regex.Pattern;

/** Names and rules for the correlation ID that ties together the log lines of one request. */
public final class CorrelationIds {

  /** Request and response header that carries the correlation ID. */
  public static final String HEADER = "X-Correlation-Id";

  /** MDC key; the logging pattern and the JSON layout print it on every line. */
  public static final String MDC_KEY = "correlationId";

  /**
   * Only IDs of this shape are accepted from clients. Anything else (including newlines, which
   * could forge log lines) is replaced by a generated ID.
   */
  private static final Pattern VALID = Pattern.compile("[A-Za-z0-9-]{8,64}");

  private CorrelationIds() {}

  /** Returns true when the candidate is safe to reuse as a correlation ID. */
  public static boolean isValid(String candidate) {
    return candidate != null && VALID.matcher(candidate).matches();
  }

  /** Returns a new random ID; a UUID is 36 characters of the accepted alphabet. */
  public static String newId() {
    return UUID.randomUUID().toString();
  }
}
