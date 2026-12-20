package com.mii.blog.security;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration(proxyBeanMethods = false)
public class PasswordConfig {

  /** The "{bcrypt}" prefix on each hash lets the algorithm be replaced later. */
  @Bean
  PasswordEncoder passwordEncoder() {
    return new DelegatingPasswordEncoder("bcrypt", Map.of("bcrypt", bcrypt()));
  }

  /**
   * BCrypt reads only the first 72 bytes, so a longer input would match a password that it merely
   * starts with.
   */
  private static PasswordEncoder bcrypt() {
    BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(12);
    return new PasswordEncoder() {
      @Override
      public String encode(CharSequence raw) {
        return bcrypt.encode(raw);
      }

      @Override
      public boolean matches(CharSequence raw, String encoded) {
        return raw.toString().getBytes(StandardCharsets.UTF_8).length <= 72
            && bcrypt.matches(raw, encoded);
      }
    };
  }
}
