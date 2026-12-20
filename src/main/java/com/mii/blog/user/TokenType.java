package com.mii.blog.user;

import java.time.Duration;

public enum TokenType {
  EMAIL(Duration.ofHours(24)),
  PASSWORD_RESET(Duration.ofMinutes(30));

  private final Duration lifetime;

  TokenType(Duration lifetime) {
    this.lifetime = lifetime;
  }

  public Duration lifetime() {
    return lifetime;
  }
}
