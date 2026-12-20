package com.mii.blog.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class PasswordConfigTest {

  private final PasswordEncoder encoder = new PasswordConfig().passwordEncoder();

  @Test
  void hashesWithBcryptCostTwelve() {
    String hash = encoder.encode("correct horse battery");

    assertThat(hash).startsWith("{bcrypt}$2a$12$");
    assertThat(encoder.matches("correct horse battery", hash)).isTrue();
    assertThat(encoder.matches("wrong horse battery", hash)).isFalse();
  }

  @Test
  void doesNotAcceptAPasswordThatOnlyStartsRight() {
    String longest = "x".repeat(72);
    String hash = encoder.encode(longest);

    assertThat(encoder.matches(longest, hash)).isTrue();
    assertThat(encoder.matches(longest + "y", hash)).isFalse();
  }
}
