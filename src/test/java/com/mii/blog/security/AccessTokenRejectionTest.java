package com.mii.blog.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * Access tokens the server does not issue: expired, from another issuer, unsigned, signed with the
 * public key as an HMAC secret, cut down to no signature, or with the subject changed. The decoder
 * and the API must both refuse each one. Every subject is a real account, so a refusal can only
 * come from the token itself.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AccessTokenRejectionTest extends PostgresTest {

  private static final String ISSUER = "mii-blog";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private JwtDecoder decoder;
  @Autowired private JwtEncoder encoder;
  @Autowired private KeyPair keys;

  @Test
  void acceptsTheTokenTheServerIssues() throws Exception {
    UUID user = user("tok_valid");
    Instant now = Instant.now();
    String token = signed(user.toString(), ISSUER, now, now.plusSeconds(600));

    assertThat(decoder.decode(token).getSubject()).isEqualTo(user.toString());
    logout(token).andExpect(status().isNoContent());
  }

  @Test
  void refusesATokenWithoutTheCredentialsVersion() throws Exception {
    UUID user = user("tok_nover");
    Instant now = Instant.now();

    refusedByApi(signed(user.toString(), ISSUER, now, now.plusSeconds(600), null));
  }

  @Test
  void refusesATokenFromBeforeAPasswordChange() throws Exception {
    UUID user = user("tok_oldpw");
    Instant now = Instant.now();
    String token = signed(user.toString(), ISSUER, now, now.plusSeconds(600));
    User account = users.findById(user).orElseThrow();
    account.changePassword("another-hash");
    users.saveAndFlush(account);

    refusedByApi(token);
  }

  @Test
  void refusesAnExpiredToken() throws Exception {
    UUID user = user("tok_expired");
    Instant past = Instant.now().minusSeconds(3600);

    refuses(signed(user.toString(), ISSUER, past, past.plusSeconds(60)));
  }

  @Test
  void refusesATokenFromAnotherIssuer() throws Exception {
    UUID user = user("tok_issuer");
    Instant now = Instant.now();

    refuses(signed(user.toString(), "someone-else", now, now.plusSeconds(600)));
  }

  @Test
  void refusesAnUnsignedToken() throws Exception {
    UUID user = user("tok_none");

    refuses(encode("{\"alg\":\"none\"}") + "." + encode(claims(user.toString(), ISSUER)) + ".");
  }

  @Test
  void refusesATokenWithItsSignatureCutOff() throws Exception {
    UUID user = user("tok_cut");
    Instant now = Instant.now();
    String token = signed(user.toString(), ISSUER, now, now.plusSeconds(600));
    String[] parts = token.split("\\.");

    refuses(parts[0] + "." + parts[1] + ".");
  }

  @Test
  void refusesAnHmacTokenKeyedWithThePublicKey() throws Exception {
    UUID user = user("tok_hmac");
    String header = encode("{\"alg\":\"HS256\"}");
    String payload = encode(claims(user.toString(), ISSUER));
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(keys.getPublic().getEncoded(), "HmacSHA256"));
    String signature =
        Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(
                mac.doFinal((header + "." + payload).getBytes(StandardCharsets.US_ASCII)));

    refuses(header + "." + payload + "." + signature);
  }

  @Test
  void refusesAValidTokenWithAnotherSubject() throws Exception {
    UUID attacker = user("tok_attacker");
    UUID victim = user("tok_victim");
    Instant now = Instant.now();
    String token = signed(attacker.toString(), ISSUER, now, now.plusSeconds(600));

    refuses(withSubject(token, victim.toString()));
  }

  /** Decoding must fail, and a call to the API must answer 401 with the bearer challenge. */
  private void refuses(String token) throws Exception {
    assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    logout(token)
        .andExpect(status().isUnauthorized())
        .andExpect(header().string("WWW-Authenticate", "Bearer"))
        .andExpect(jsonPath("$.type").value("urn:mii:problem:unauthorized"));
  }

  /**
   * The decoder only checks the token itself; the account's credentials version is checked by the
   * API.
   */
  private void refusedByApi(String token) throws Exception {
    logout(token)
        .andExpect(status().isUnauthorized())
        .andExpect(header().string("WWW-Authenticate", "Bearer"))
        .andExpect(jsonPath("$.type").value("urn:mii:problem:unauthorized"));
  }

  private ResultActions logout(String token) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/logout")
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"refreshToken\":\"not-a-real-token\"}"));
  }

  /** A token for a new account, whose credentials version is 0. */
  private String signed(String subject, String issuer, Instant issuedAt, Instant expiresAt) {
    return signed(subject, issuer, issuedAt, expiresAt, 0);
  }

  /** A null version leaves the claim out, as a token issued before the claim existed would. */
  private String signed(
      String subject, String issuer, Instant issuedAt, Instant expiresAt, Integer version) {
    JwtClaimsSet.Builder claims =
        JwtClaimsSet.builder()
            .issuer(issuer)
            .subject(subject)
            .id(UUID.randomUUID().toString())
            .issuedAt(issuedAt)
            .expiresAt(expiresAt);
    if (version != null) {
      claims.claim(AccessTokens.VERSION_CLAIM, version);
    }
    JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
    return encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
  }

  private static String claims(String subject, String issuer) {
    long now = Instant.now().getEpochSecond();
    return "{\"iss\":\"%s\",\"sub\":\"%s\",\"iat\":%d,\"exp\":%d}"
        .formatted(issuer, subject, now, now + 600);
  }

  private static String withSubject(String token, String subject) {
    String[] parts = token.split("\\.");
    String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
    String forged =
        payload.replaceFirst("\"sub\"\\s*:\\s*\"[^\"]+\"", "\"sub\":\"" + subject + "\"");
    if (forged.equals(payload)) {
      throw new IllegalStateException("The token has no subject to replace");
    }
    return parts[0] + "." + encode(forged) + "." + parts[2];
  }

  private static String encode(String json) {
    return Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(json.getBytes(StandardCharsets.UTF_8));
  }

  private UUID user(String name) {
    User user = new User(name, name + "@example.com", "hash");
    user.setEmailVerified(true);
    return users.saveAndFlush(user).getId();
  }
}
