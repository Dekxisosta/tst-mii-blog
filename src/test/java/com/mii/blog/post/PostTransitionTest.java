package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.user.Role;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Every change of status, from each state a post can be in. */
class PostTransitionTest extends PostLifecycleSupport {

  /** Puts a new draft into the state, by the API, as its author would. */
  private UUID reach(Account author, String state, Instant later) throws Exception {
    UUID id = newDraft(author);
    switch (state) {
      case "DRAFT" -> {}
      case "SCHEDULED" -> change(author, id, "SCHEDULED", later).andExpect(status().isOk());
      case "ARCHIVED" -> change(author, id, "ARCHIVED", null).andExpect(status().isOk());
      case "PUBLISHED" -> change(author, id, "PUBLISHED", null).andExpect(status().isOk());
      case "PUBLISHED_THEN_ARCHIVED" -> {
        change(author, id, "PUBLISHED", null).andExpect(status().isOk());
        change(author, id, "ARCHIVED", null).andExpect(status().isOk());
      }
      case "PUBLISHED_THEN_DRAFT" -> {
        change(author, id, "PUBLISHED", null).andExpect(status().isOk());
        change(author, id, "DRAFT", null).andExpect(status().isOk());
      }
      default -> throw new IllegalArgumentException(state);
    }
    return id;
  }

  /** The status that {@link #reach} leaves the post in. */
  private static String reachedStatus(String state) {
    return state.contains("_THEN_") ? state.substring(state.indexOf("_THEN_") + 6) : state;
  }

  private String statusOf(UUID id) {
    return jdbc.queryForObject("select status from posts where id = ?", String.class, id);
  }

  private String publishedAtOf(UUID id) {
    return jdbc.queryForObject(
        "select coalesce(published_at::text, '') from posts where id = ?", String.class, id);
  }

  /**
   * Only a post that was never published can be scheduled: the other states answer 409. Every other
   * change is allowed, and the first publication date is kept.
   */
  @ParameterizedTest
  @CsvSource({
    "DRAFT,DRAFT,true",
    "DRAFT,SCHEDULED,true",
    "DRAFT,PUBLISHED,true",
    "DRAFT,ARCHIVED,true",
    "SCHEDULED,DRAFT,true",
    "SCHEDULED,SCHEDULED,true",
    "SCHEDULED,PUBLISHED,true",
    "SCHEDULED,ARCHIVED,true",
    "ARCHIVED,DRAFT,true",
    "ARCHIVED,SCHEDULED,true",
    "ARCHIVED,PUBLISHED,true",
    "ARCHIVED,ARCHIVED,true",
    "PUBLISHED,DRAFT,true",
    "PUBLISHED,SCHEDULED,false",
    "PUBLISHED,PUBLISHED,true",
    "PUBLISHED,ARCHIVED,true",
    "PUBLISHED_THEN_ARCHIVED,DRAFT,true",
    "PUBLISHED_THEN_ARCHIVED,SCHEDULED,false",
    "PUBLISHED_THEN_ARCHIVED,PUBLISHED,true",
    "PUBLISHED_THEN_ARCHIVED,ARCHIVED,true",
    "PUBLISHED_THEN_DRAFT,DRAFT,true",
    "PUBLISHED_THEN_DRAFT,SCHEDULED,false",
    "PUBLISHED_THEN_DRAFT,PUBLISHED,true",
    "PUBLISHED_THEN_DRAFT,ARCHIVED,true"
  })
  void everyChangeIsAnsweredAsTheSpecSays(String from, String to, boolean allowed)
      throws Exception {
    Account author = account(Role.AUTHOR);
    Instant later = clock.instant().plus(Duration.ofHours(1));
    UUID id = reach(author, from, later);
    assertThat(statusOf(id)).isEqualTo(reachedStatus(from));
    String publishedBefore = publishedAtOf(id);

    var request = change(author, id, to, to.equals("SCHEDULED") ? later : null);

    if (allowed) {
      request.andExpect(status().isOk()).andExpect(jsonPath("$.status").value(to));
      assertThat(statusOf(id)).isEqualTo(to);
      if (to.equals("SCHEDULED")) {
        request.andExpect(jsonPath("$.publishAt").value(later.toString()));
      } else {
        request.andExpect(jsonPath("$.publishAt").isEmpty());
      }
      if (publishedBefore.isEmpty() && to.equals("PUBLISHED")) {
        assertThat(publishedAtOf(id)).isNotEmpty();
      } else {
        assertThat(publishedAtOf(id)).isEqualTo(publishedBefore);
      }
    } else {
      request
          .andExpect(status().isConflict())
          .andExpect(jsonPath("$.type").value("urn:mii:problem:invalid-status-change"));
      assertThat(statusOf(id)).isEqualTo(reachedStatus(from));
      assertThat(publishedAtOf(id)).isEqualTo(publishedBefore);
    }
  }
}
