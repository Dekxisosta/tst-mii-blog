package com.mii.blog.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param privateKey RSA key in PKCS#8 PEM form, or blank
 */
@ConfigurationProperties("mii.security.jwt")
public record JwtProperties(Duration accessTtl, Duration refreshTtl, String privateKey) {

  @Override
  public String toString() {
    return "JwtProperties[accessTtl=" + accessTtl + ", refreshTtl=" + refreshTtl + "]";
  }
}
