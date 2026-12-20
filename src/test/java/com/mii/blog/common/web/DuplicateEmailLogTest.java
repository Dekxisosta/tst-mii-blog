package com.mii.blog.common.web;

import static java.util.stream.Collectors.joining;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

/**
 * The PostgreSQL driver puts the offending value in its error message ("Key (email)=(...) already
 * exists"). Our configuration turns that detail off, so the address must not reach the exception
 * chain or this process's log output.
 */
@SpringBootTest
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class DuplicateEmailLogTest extends PostgresTest {

  /**
   * Logger name of the embedded server's relayed output, matched in the abbreviated or full form.
   */
  private static final String EMBEDDED_SERVER_LOGGER = "embedded.EmbeddedPostgres";

  @Autowired private UserRepository users;

  @Test
  void duplicateEmailDoesNotLeakTheAddressIntoExceptionsOrLogs(CapturedOutput output) {
    String address = "dup-" + UUID.randomUUID() + "@example.com";
    users.saveAndFlush(
        new User("first-" + UUID.randomUUID().toString().substring(0, 8), address, "hash"));

    assertThatThrownBy(() ->
            users.saveAndFlush(
                new User(
                    "second-" + UUID.randomUUID().toString().substring(0, 8), address, "hash")))
        .isInstanceOf(DataIntegrityViolationException.class)
        .satisfies(e -> {
          for (Throwable t = e; t != null; t = t.getCause()) {
            assertThat(String.valueOf(t.getMessage())).doesNotContain(address);
          }
        });

    // The embedded server relays its own log (including its DETAIL line) through this JVM's
    // logger; that is the server's output, not ours, so those lines are left out.
    String ourLog =
        output
            .getAll()
            .lines()
            .filter(line -> !line.contains(EMBEDDED_SERVER_LOGGER))
            .collect(joining("\n"));
    assertThat(ourLog).doesNotContain(address);
  }
}
