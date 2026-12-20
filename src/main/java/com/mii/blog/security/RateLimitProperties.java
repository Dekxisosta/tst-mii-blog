package com.mii.blog.security;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Start-up fails when a limit is missing: there is no unlimited default. */
@Validated
@ConfigurationProperties("mii.security.rate-limit")
record RateLimitProperties(
    @Positive int maxEntries,
    @NotNull @Valid Rule login,
    @NotNull @Valid Rule register,
    @NotNull @Valid Rule forgotPassword,
    @NotNull @Valid Rule resetPassword,
    @NotNull @Valid Rule forgotPasswordEmail) {

  /** {@code capacity} requests at once, refilled evenly over {@code period}. */
  record Rule(@Positive int capacity, @NotNull Duration period) {}

  Rule rule(RateLimit limit) {
    return switch (limit) {
      case LOGIN -> login;
      case REGISTER -> register;
      case FORGOT_PASSWORD -> forgotPassword;
      case RESET_PASSWORD -> resetPassword;
      case FORGOT_PASSWORD_EMAIL -> forgotPasswordEmail;
    };
  }
}
