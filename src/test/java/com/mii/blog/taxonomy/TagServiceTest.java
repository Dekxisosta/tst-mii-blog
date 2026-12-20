package com.mii.blog.taxonomy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mii.blog.common.error.InvalidFieldException;
import com.mii.blog.support.PostgresTest;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.transaction.support.TransactionTemplate;

/** Not transactional: two transactions have to meet in the database. */
@SpringBootTest
@WithMockUser(roles = "AUTHOR")
class TagServiceTest extends PostgresTest {

  @Autowired private TagService service;
  @Autowired private TagRepository tags;
  @Autowired private TransactionTemplate transaction;

  @Test
  void createsMissingTagsAndReusesExistingOnes() {
    String id = unique();

    List<Tag> first = service.findOrCreate(List.of("  Spring " + id + " ", "Java " + id));
    List<Tag> second =
        service.findOrCreate(List.of("java-" + id, "SPRING " + id, "spring " + id, "New " + id));

    assertThat(first).extracting(Tag::getName).containsExactly("Spring " + id, "Java " + id);
    assertThat(second)
        .extracting(Tag::getName)
        .containsExactly("Java " + id, "Spring " + id, "New " + id);
    assertThat(second.get(0).getId()).isEqualTo(first.get(1).getId());
    assertThat(second.get(0).getCreatedAt()).isNotNull();
  }

  @Test
  void givesNothingForNoNames() {
    assertThat(service.findOrCreate(null)).isEmpty();
    assertThat(service.findOrCreate(List.of())).isEmpty();
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(
      strings = {
        "",
        "   ",
        "a\u0000b",
        "!!!",
        "123456789012345678901234567890123456789012345678901"
      })
  void refusesABadNameAndCreatesNothing(String bad) {
    String good = "good-" + unique();
    List<String> names = new ArrayList<>();
    names.add(good);
    names.add(bad);

    assertThatThrownBy(() -> service.findOrCreate(names)).isInstanceOf(InvalidFieldException.class);

    assertThat(tags.findBySlugIn(List.of(good))).isEmpty();
  }

  @Test
  void allowsFiftyTagsAndNoMore() {
    String id = unique();
    List<String> names = IntStream.range(0, 51).mapToObj(i -> id + " " + i).toList();

    assertThatThrownBy(() -> service.findOrCreate(names)).isInstanceOf(InvalidFieldException.class);
    assertThat(service.findOrCreate(names.subList(0, 50))).hasSize(50);
  }

  @Test
  @WithMockUser(roles = "USER")
  void refusesReaders() {
    assertThatThrownBy(() -> service.findOrCreate(List.of("any")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void givesBothRequestsTheSameTagWhenTheyCreateItAtOnce() throws Exception {
    String name = "race " + unique();
    CountDownLatch inserted = new CountDownLatch(1);
    CountDownLatch commit = new CountDownLatch(1);

    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      // The mock user is bound to this thread, so each worker gets it handed over.
      SecurityContext context = SecurityContextHolder.getContext();
      Future<UUID> first =
          pool.submit(() -> {
            SecurityContextHolder.setContext(context);
            return transaction.execute(status -> {
              UUID id = service.findOrCreate(List.of(name)).getFirst().getId();
              inserted.countDown();
              await(commit);
              return id;
            });
          });
      assertThat(inserted.await(10, TimeUnit.SECONDS)).isTrue();
      Future<UUID> second =
          pool.submit(() -> {
            SecurityContextHolder.setContext(context);
            return service.findOrCreate(List.of(name)).getFirst().getId();
          });
      // It waits for the first transaction, which has not committed yet.
      assertThatThrownBy(() -> second.get(500, TimeUnit.MILLISECONDS))
          .isInstanceOf(TimeoutException.class);
      commit.countDown();

      assertThat(second.get(10, TimeUnit.SECONDS)).isEqualTo(first.get(10, TimeUnit.SECONDS));
    }
  }

  private static void await(CountDownLatch latch) {
    try {
      latch.await(10, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      throw new IllegalStateException(e);
    }
  }

  private static String unique() {
    return "t" + UUID.randomUUID().toString().substring(0, 8);
  }
}
