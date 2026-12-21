package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.user.Role;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

/**
 * The scheduler runs by itself: nothing here calls it. A short interval keeps the test quick, and
 * the context is closed afterwards so that its scheduler does not keep publishing for other tests.
 */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = "mii.posts.scheduler-interval=200ms")
class PostSchedulerRunsTest extends PostLifecycleSupport {

  @Test
  void publishesADuePostWithoutBeingAskedTo() throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = newDraft(author);
    change(author, id, "SCHEDULED", clock.instant().plus(Duration.ofMinutes(5)))
        .andExpect(status().isOk());

    clock.advance(Duration.ofMinutes(5));
    String status = "SCHEDULED";
    long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
    while (!status.equals("PUBLISHED") && System.nanoTime() < deadline) {
      Thread.sleep(100);
      status = jdbc.queryForObject("select status from posts where id = ?", String.class, id);
    }

    assertThat(status).isEqualTo("PUBLISHED");
    assertThat(version(id)).isEqualTo(2);
  }
}
