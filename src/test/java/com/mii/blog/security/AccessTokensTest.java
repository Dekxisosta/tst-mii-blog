package com.mii.blog.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;

class AccessTokensTest {

  private final JwtConfig config = new JwtConfig();
  private final JwtProperties properties =
      new JwtProperties(Duration.ofMinutes(15), Duration.ofDays(7), "");

  @Test
  void signsAShortLivedRs256TokenForTheUser() {
    KeyPair keys = SigningKeys.load("", environment("test"));
    UUID userId = UUID.randomUUID();

    String token = new AccessTokens(config.jwtEncoder(keys), properties).issue(userId, 3);
    Jwt jwt = config.jwtDecoder(keys).decode(token);

    assertThat(jwt.getHeaders()).containsEntry("alg", "RS256");
    assertThat(jwt.getSubject()).isEqualTo(userId.toString());
    assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt()))
        .isEqualTo(Duration.ofMinutes(15));
    assertThat(jwt.getClaims()).containsOnlyKeys("iss", "sub", "jti", "iat", "exp", "ver");
    assertThat(jwt.<Long>getClaim("ver")).isEqualTo(3L);
  }

  @Test
  void rejectsATokenSignedWithAnotherKey() {
    KeyPair keys = SigningKeys.load("", environment("test"));
    KeyPair other = SigningKeys.load("", environment("test"));
    String token =
        new AccessTokens(config.jwtEncoder(other), properties).issue(UUID.randomUUID(), 0);

    assertThatThrownBy(() -> config.jwtDecoder(keys).decode(token))
        .isInstanceOf(JwtException.class);
  }

  @Test
  void readsAPemKey() throws Exception {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    KeyPair generated = generator.generateKeyPair();
    String body = Base64.getMimeEncoder().encodeToString(generated.getPrivate().getEncoded());
    // Assembled in parts so that secret scanners do not take this for a committed key.
    String marker = "PRIVATE " + "KEY-----";
    String pem = "-----BEGIN " + marker + "\n" + body + "\n-----END " + marker + "\n";

    KeyPair loaded = SigningKeys.load(pem, environment("prod"));

    assertThat(loaded.getPublic()).isEqualTo(generated.getPublic());
  }

  @Test
  void refusesToStartWithoutAKeyOutsideLocalAndTest() {
    for (MockEnvironment environment :
        new MockEnvironment[] {environment(), environment("prod"), environment("prod", "local")}) {
      assertThatThrownBy(() -> SigningKeys.load("", environment))
          .hasMessage("MII_JWT_PRIVATE_KEY is not set");
    }
  }

  @Test
  void doesNotEchoABadKey() {
    assertThatThrownBy(() -> SigningKeys.load("c2VjcmV0", environment("prod")))
        .hasMessage("MII_JWT_PRIVATE_KEY is not an RSA PKCS#8 private key")
        .hasNoCause();
  }

  private static MockEnvironment environment(String... profiles) {
    MockEnvironment environment = new MockEnvironment();
    environment.setActiveProfiles(profiles);
    return environment;
  }
}
