package com.mii.blog.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CorrelationIdsTest {

  @ParameterizedTest
  @ValueSource(
      strings = {
        "abcdefgh",
        "ABCDEFGH-1234",
        "0123456789-abcdef0123456789-abcdef0123456789-abcdef0123456789",
        "123e4567-e89b-12d3-a456-426614174000"
      })
  void acceptsIdsOfTheAllowedShape(String candidate) {
    assertThat(CorrelationIds.isValid(candidate)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "short7",
        "abcdefg\n",
        "abcdefgh\nINFO forged line",
        "abcdefgh\r\n",
        "abc def gh",
        "abc_defgh",
        "abc.defgh",
        "abc/defgh",
        "abc%0Adefgh",
        "ünïcödé-id",
        " abcdefgh",
        "abcdefgh "
      })
  void rejectsIdsThatCouldForgeOrBreakLogs(String candidate) {
    assertThat(CorrelationIds.isValid(candidate)).isFalse();
  }

  @Test
  void rejectsIdsLongerThan64Characters() {
    assertThat(CorrelationIds.isValid("a".repeat(64))).isTrue();
    assertThat(CorrelationIds.isValid("a".repeat(65))).isFalse();
  }

  @Test
  void rejectsNull() {
    assertThat(CorrelationIds.isValid(null)).isFalse();
  }

  @Test
  void generatedIdsAreValidAndUnique() {
    String first = CorrelationIds.newId();
    String second = CorrelationIds.newId();

    assertThat(CorrelationIds.isValid(first)).isTrue();
    assertThat(CorrelationIds.isValid(second)).isTrue();
    assertThat(first).isNotEqualTo(second);
  }
}
