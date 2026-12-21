package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

import com.mii.blog.user.Role;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/** Requests that arrive at the same moment: one takes effect, the others are answered cleanly. */
class PostLifecycleRaceTest extends PostLifecycleSupport {

  private static final int CALLERS = 8;

  /** Starts every call at once and returns the status of each answer. */
  private List<Integer> together(List<Callable<Integer>> calls) throws Exception {
    ExecutorService pool = Executors.newFixedThreadPool(calls.size());
    CyclicBarrier start = new CyclicBarrier(calls.size());
    try {
      List<Future<Integer>> answers = new ArrayList<>();
      for (Callable<Integer> call : calls) {
        answers.add(
            pool.submit(() -> {
              start.await(10, TimeUnit.SECONDS);
              return call.call();
            }));
      }
      List<Integer> statuses = new ArrayList<>();
      for (Future<Integer> answer : answers) {
        statuses.add(answer.get(30, TimeUnit.SECONDS));
      }
      return statuses;
    } finally {
      pool.shutdownNow();
    }
  }

  private Callable<Integer> deleteCall(Account author, UUID id) {
    return () ->
        send(delete("/api/v1/posts/{id}", id), author, "").andReturn().getResponse().getStatus();
  }

  private Callable<Integer> statusCall(Account author, UUID id, String status, long version) {
    return () -> {
      Map<String, Object> body = new HashMap<>();
      body.put("status", status);
      body.put("version", version);
      return send(patch("/api/v1/posts/{id}/status", id), author, body)
          .andReturn()
          .getResponse()
          .getStatus();
    };
  }

  @Test
  void concurrentDeletesTakeEffectOnce() throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = newDraft(author);
    List<Callable<Integer>> calls = new ArrayList<>();
    for (int i = 0; i < CALLERS; i++) {
      calls.add(deleteCall(author, id));
    }

    List<Integer> statuses = together(calls);

    Collections.sort(statuses);
    assertThat(statuses).containsExactly(204, 404, 404, 404, 404, 404, 404, 404);
    assertThat(version(id)).isEqualTo(1);
  }

  @Test
  void concurrentStatusChangesWithOneVersionTakeEffectOnce() throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = newDraft(author);
    List<Callable<Integer>> calls = new ArrayList<>();
    for (int i = 0; i < CALLERS; i++) {
      calls.add(statusCall(author, id, "PUBLISHED", 0));
    }

    List<Integer> statuses = together(calls);

    Collections.sort(statuses);
    assertThat(statuses).containsExactly(200, 409, 409, 409, 409, 409, 409, 409);
    assertThat(version(id)).isEqualTo(1);
    assertThat(jdbc.queryForObject("select status from posts where id = ?", String.class, id))
        .isEqualTo("PUBLISHED");
  }

  /**
   * A status change and a delete at the same moment. Whichever wins, no answer is a 500, and the
   * version went up once for each change that was answered 200 or 204. A success never lands on a
   * post that was deleted before it.
   */
  @Test
  void aStatusChangeRacingADeleteNeverLosesAnUpdate() throws Exception {
    Account author = account(Role.AUTHOR);
    for (int round = 0; round < 20; round++) {
      UUID id = newDraft(author);
      List<Callable<Integer>> calls =
          List.of(statusCall(author, id, "ARCHIVED", 0), deleteCall(author, id));

      List<Integer> statuses = together(calls);

      int changed = statuses.get(0);
      int deleted = statuses.get(1);
      assertThat(changed).as("status change, round %d", round).isIn(200, 404, 409);
      assertThat(deleted).as("delete, round %d", round).isIn(204, 404);
      boolean isDeleted =
          jdbc.queryForObject(
              "select deleted_at is not null from posts where id = ?", Boolean.class, id);
      assertThat(isDeleted).as("deleted, round %d", round).isEqualTo(deleted == 204);
      assertThat(version(id))
          .as("version, round %d", round)
          .isEqualTo((changed == 200 ? 1 : 0) + (deleted == 204 ? 1 : 0));
      if (changed == 200 && isDeleted) {
        // The change came first, so the status it set is the one kept.
        assertThat(jdbc.queryForObject("select status from posts where id = ?", String.class, id))
            .isEqualTo("ARCHIVED");
      }
    }
  }
}
