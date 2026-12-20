package com.mii.blog.security;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/**
 * Issues access tokens. They name only the user: role and status are read from the database on each
 * request.
 */
@Component
class AccessTokens {

  static final String ISSUER = "mii-blog";
  static final String VERSION_CLAIM = "ver";

  private final JwtEncoder encoder;
  private final Duration ttl;

  AccessTokens(JwtEncoder encoder, JwtProperties properties) {
    this.encoder = encoder;
    this.ttl = properties.accessTtl();
  }

  String issue(UUID userId, int credentialsVersion) {
    Instant now = Instant.now();
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer(ISSUER)
            .subject(userId.toString())
            .claim(VERSION_CLAIM, credentialsVersion)
            .id(UUID.randomUUID().toString())
            .issuedAt(now)
            .expiresAt(now.plus(ttl))
            .build();
    JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
    return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
  }

  long ttlSeconds() {
    return ttl.toSeconds();
  }
}
