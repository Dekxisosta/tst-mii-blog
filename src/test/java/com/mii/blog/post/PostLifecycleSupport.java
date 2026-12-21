package com.mii.blog.post;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.admin.AuditLog;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.ResultActions;

/** Drafts whose status can be changed, and a clock that the test moves. */
@Import(PostLifecycleSupport.TestTime.class)
abstract class PostLifecycleSupport extends PostApiSupport {

  static final class MovableClock extends Clock {

    private volatile Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

    void reset() {
      now = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    void advance(java.time.Duration time) {
      now = now.plus(time);
    }

    @Override
    public Instant instant() {
      return now;
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class TestTime {

    @Bean
    @Primary
    MovableClock movableClock() {
      return new MovableClock();
    }
  }

  @Autowired protected MovableClock clock;
  @Autowired protected AuditLog audit;

  @BeforeEach
  void resetClock() {
    clock.reset();
  }

  protected UUID newDraft(Account author) throws Exception {
    return UUID.fromString(JsonPath.read(create(author, draft()), "$.id"));
  }

  protected long version(UUID id) {
    return jdbc.queryForObject("select version from posts where id = ?", Long.class, id);
  }

  /** Changes the status, naming the current version. */
  protected ResultActions change(Account account, UUID id, String status, Instant publishAt)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("status", status);
    body.put("publishAt", publishAt);
    body.put("version", version(id));
    return send(patch("/api/v1/posts/{id}/status", id), account, body);
  }
}
