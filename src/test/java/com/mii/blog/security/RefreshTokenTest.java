package com.mii.blog.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Not transactional: what matters here is what gets committed. */
@SpringBootTest
@AutoConfigureMockMvc
class RefreshTokenTest extends PostgresTest {

  @Autowired private MockMvc mvc;
  @Autowired private TokenService service;
  @Autowired private RefreshTokenRepository tokens;
  @Autowired private UserRepository users;

  @Test
  void rotatesTheTokenWithinItsFamily() throws Exception {
    UUID userId = user();
    String first = service.signIn(userId, 0).refreshToken();

    refresh(first).andExpect(status().isOk()).andExpect(jsonPath("$.refreshToken").isNotEmpty());

    assertThat(tokens.findByUserId(userId)).hasSize(2);
    assertThat(tokens.findByUserId(userId))
        .extracting(RefreshToken::getFamilyId)
        .containsOnly(tokens.findByTokenHash(OpaqueTokens.hash(first)).orElseThrow().getFamilyId());
    assertThat(live(userId)).hasSize(1);
  }

  @Test
  void revokesTheFamilyWhenARotatedTokenComesBack() throws Exception {
    UUID userId = user();
    String first = service.signIn(userId, 0).refreshToken();
    String otherSignIn = service.signIn(userId, 0).refreshToken();
    String second = service.refresh(first).refreshToken();

    refresh(first)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:invalid-refresh-token"));

    refresh(second).andExpect(status().isUnauthorized());
    // Only the family of the stolen token ends.
    refresh(otherSignIn).andExpect(status().isOk());
  }

  @Test
  void refusesUnknownExpiredAndDeactivated() throws Exception {
    UUID userId = user();
    tokens.saveAndFlush(
        new RefreshToken(
            userId,
            UUID.randomUUID(),
            OpaqueTokens.hash("expired-" + userId),
            Instant.now().minusSeconds(1)));
    refresh("expired-" + userId).andExpect(status().isUnauthorized());
    refresh("unknown").andExpect(status().isUnauthorized());

    String token = service.signIn(userId, 0).refreshToken();
    User user = users.findById(userId).orElseThrow();
    user.setEnabled(false);
    users.saveAndFlush(user);

    refresh(token).andExpect(status().isUnauthorized());
    assertThat(tokens.findByTokenHash(OpaqueTokens.hash(token)).orElseThrow().getRevokedAt())
        .isNotNull();
  }

  @RepeatedTest(5)
  void letsOnlyOneOfTwoConcurrentRefreshesWinAndThenEndsTheFamily() throws Exception {
    UUID userId = user();
    String token = service.signIn(userId, 0).refreshToken();

    assertThat(concurrently(token, token)).isEqualTo(1);

    assertThat(live(userId)).isEmpty();
  }

  @RepeatedTest(5)
  void leavesNothingAliveWhenReuseRacesWithARefresh() throws Exception {
    UUID userId = user();
    String first = service.signIn(userId, 0).refreshToken();
    String second = service.refresh(first).refreshToken();

    concurrently(first, second);

    assertThat(live(userId)).isEmpty();
    assertThatThrownBy(() -> service.refresh(second))
        .isInstanceOf(InvalidRefreshTokenException.class);
  }

  @Test
  void issuesNothingForAPasswordThatChangedMeanwhile() {
    UUID userId = user();
    User user = users.findById(userId).orElseThrow();
    user.changePassword("new-hash");
    users.saveAndFlush(user);

    assertThatThrownBy(() -> service.signIn(userId, 0)).isInstanceOf(LoginException.class);
    assertThat(tokens.findByUserId(userId)).isEmpty();
  }

  /** Refreshes both at the same moment and returns how many succeeded. */
  private long concurrently(String one, String other) throws Exception {
    CyclicBarrier start = new CyclicBarrier(2);
    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      List<Future<Boolean>> results =
          List.of(one, other).stream()
              .map(token ->
                  executor.submit(() -> {
                    start.await();
                    try {
                      service.refresh(token);
                      return true;
                    } catch (InvalidRefreshTokenException e) {
                      return false;
                    }
                  }))
              .toList();
      long succeeded = 0;
      for (Future<Boolean> result : results) {
        succeeded += result.get() ? 1 : 0;
      }
      return succeeded;
    }
  }

  private List<RefreshToken> live(UUID userId) {
    return tokens.findByUserId(userId).stream().filter(t -> t.getRevokedAt() == null).toList();
  }

  private ResultActions refresh(String token) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/refresh")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"refreshToken\":\"" + token + "\"}"));
  }

  private UUID user() {
    String name = "rt_" + UUID.randomUUID().toString().substring(0, 8);
    User user = new User(name, name + "@example.com", "hash");
    user.setEmailVerified(true);
    return users.saveAndFlush(user).getId();
  }
}
