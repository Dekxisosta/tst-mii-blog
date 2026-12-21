package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;

import com.mii.blog.user.Role;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class PostRevisionLimitTest extends PostRevisionSupport {

  @Test
  void keepsTheLatestTwentyOfOnePostOnly() throws Exception {
    Account author = account(Role.AUTHOR);
    Draft draft = saved(author);
    Draft other = saved(author);

    for (int i = 1; i <= 25; i++) {
      change(author, draft, "title", "Title " + i);
    }

    assertThat(storedTitles(draft))
        .containsExactlyElementsOf(
            IntStream.rangeClosed(6, 25).mapToObj(i -> "Title " + i).toList());
    assertThat(storedTitles(other)).hasSize(1);
  }

  @Test
  void changesMadeAtOnceNeverPassTheLimit() throws Exception {
    Account author = account(Role.AUTHOR);
    Draft draft = saved(author);
    for (int i = 1; i < 20; i++) {
      change(author, draft, "title", "Title " + i);
    }
    draft.body().put("title", "Last");
    Callable<Integer> change = () -> update(author, draft).andReturn().getResponse().getStatus();

    List<Integer> statuses = new ArrayList<>();
    try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
      for (Future<Integer> result : pool.invokeAll(Collections.nCopies(4, change))) {
        statuses.add(result.get());
      }
    }

    assertThat(statuses).containsExactlyInAnyOrder(200, 409, 409, 409);
    assertThat(storedTitles(draft)).hasSize(20).endsWith("Title 19", "Last");
  }
}
