package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ReadingTimeTest {

  private final MarkdownRenderer renderer = new MarkdownRenderer();

  @ParameterizedTest
  @CsvSource({"0, 1", "1, 1", "200, 1", "201, 2", "400, 2", "401, 3"})
  void roundsUpWithAMinimumOfOne(int words, int minutes) {
    assertThat(minutesFor("word ".repeat(words))).isEqualTo(minutes);
  }

  @Test
  void doesNotCountMarkupOrPunctuation() {
    String markdown =
        "# one\n\n- **two** — [three](https://example.com/a/b \"not counted\")\n\n".repeat(66)
            + "one two";

    assertThat(minutesFor(markdown)).isEqualTo(1);
  }

  @Test
  void formattingInsideAWordDoesNotSplitIt() {
    assertThat(minutesFor("un*believ*able ".repeat(200))).isEqualTo(1);
  }

  @Test
  void countsCellsAndLinesSeparately() {
    String table = "|a|b|\n|-|-|\n" + "|c|d|\n".repeat(100);

    assertThat(minutesFor(table)).isEqualTo(2);
  }

  private int minutesFor(String markdown) {
    return ReadingTime.minutes(renderer.render(markdown));
  }
}
