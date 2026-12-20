package com.mii.blog.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class SlugsTest {

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "Hello, World!|hello-world",
        "  -- Spring   Boot 4.2 --  |spring-boot-4-2",
        "Crème Brûlée à l'été|creme-brulee-a-lete",
        "Straße, Æsir og Øl|strasse-aesir-og-ol",
        "ＡＢＣ ½|abc-1-2",
        "../../etc/passwd|etc-passwd",
        "日本語|post",
        "!!!|post"
      })
  void buildsSlugFromTitle(String title, String slug) {
    assertThat(Slugs.fromTitle(title)).isEqualTo(slug);
  }

  @Test
  void emptyTitleGivesPost() {
    assertThat(Slugs.fromTitle("")).isEqualTo("post");
  }

  @Test
  void cutsAtOneHundredWithoutATrailingHyphen() {
    assertThat(Slugs.fromTitle("a".repeat(200))).isEqualTo("a".repeat(100));
    assertThat(Slugs.fromTitle("a".repeat(99) + " b")).isEqualTo("a".repeat(99));
  }

  @ParameterizedTest
  @ValueSource(strings = {"a", "post-2", "2026-in-review"})
  void acceptsWellFormedSlugs(String slug) {
    assertThat(Slugs.isValid(slug)).isTrue();
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"-a", "a-", "a--b", "A", "a b", "a_b", "é", "a/b", "..", "a\n", "a%2f"})
  void refusesOtherSlugs(String slug) {
    assertThat(Slugs.isValid(slug)).isFalse();
  }

  @Test
  void limitsHandWrittenSlugsToOneHundred() {
    assertThat(Slugs.isValid("a".repeat(100))).isTrue();
    assertThat(Slugs.isValid("a".repeat(101))).isFalse();
  }
}
