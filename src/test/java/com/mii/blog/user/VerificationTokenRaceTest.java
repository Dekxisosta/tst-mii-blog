package com.mii.blog.user;

import com.mii.blog.support.PostgresTest;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Not transactional: two requests have to run in their own transactions. */
@SpringBootTest
class VerificationTokenRaceTest extends PostgresTest {

  @Autowired private RegistrationService registration;
  @Autowired private VerificationTokenService tokens;
  @Autowired private UserRepository users;

  @RepeatedTest(10)
  void usingATokenWhileANewOneIsIssuedDoesNotDeadlock() throws Exception {
    String name = "race_" + UUID.randomUUID().toString().substring(0, 8);
    UUID userId = users.save(new User(name, name + "@example.com", "hash")).getId();
    String token = tokens.issue(userId, TokenType.EMAIL);
    CyclicBarrier start = new CyclicBarrier(2);

    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      Future<?> verify =
          executor.submit(() -> {
            start.await();
            try {
              registration.verifyEmail(token);
            } catch (InvalidTokenException e) {
              // The new token came first, which is fine.
            }
            return null;
          });
      Future<?> issue =
          executor.submit(() -> {
            start.await();
            return tokens.issue(userId, TokenType.EMAIL);
          });
      verify.get();
      issue.get();
    }
  }
}
