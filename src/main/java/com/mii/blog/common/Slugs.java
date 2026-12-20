package com.mii.blog.common;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/** Slugs are {@code a-z0-9} words joined by single hyphens. */
public final class Slugs {

  public static final int MAX_LENGTH = 100;
  private static final String FALLBACK = "post";

  /** What a slug looks like, for validation annotations. */
  public static final String REGEX = "[a-z0-9]+(?:-[a-z0-9]+)*";

  private static final Pattern VALID = Pattern.compile(REGEX);
  private static final Pattern MARKS = Pattern.compile("\\p{M}+");
  private static final Pattern APOSTROPHES = Pattern.compile("['’]");
  private static final Pattern SEPARATORS = Pattern.compile("[^a-z0-9]+");
  private static final Pattern EDGE_HYPHENS = Pattern.compile("^-|-$");

  /** Letters that Unicode does not split into a plain letter and an accent. */
  private static final Map<String, String> LETTERS =
      Map.of(
          "ß", "ss", "æ", "ae", "œ", "oe", "ø", "o", "đ", "d", "ð", "d", "ł", "l", "þ", "th", "ı",
          "i");

  private Slugs() {}

  /** The slug of a title, or {@code post} when the title has nothing usable. */
  public static String fromTitle(String title) {
    return fromText(title).orElse(FALLBACK);
  }

  /** The slug of a text, or empty when it has no letter or digit that a slug can carry. */
  public static Optional<String> fromText(String source) {
    String text = Normalizer.normalize(source, Normalizer.Form.NFKD);
    text = MARKS.matcher(text).replaceAll("").toLowerCase(Locale.ROOT);
    for (var letter : LETTERS.entrySet()) {
      text = text.replace(letter.getKey(), letter.getValue());
    }
    text = APOSTROPHES.matcher(text).replaceAll("");
    text = trim(SEPARATORS.matcher(text).replaceAll("-"));
    if (text.length() > MAX_LENGTH) {
      text = trim(text.substring(0, MAX_LENGTH));
    }
    return Optional.of(text).filter(slug -> !slug.isEmpty());
  }

  /** Whether a slug written by hand may be used as it is. */
  public static boolean isValid(String slug) {
    return slug != null && slug.length() <= MAX_LENGTH && VALID.matcher(slug).matches();
  }

  private static String trim(String slug) {
    return EDGE_HYPHENS.matcher(slug).replaceAll("");
  }
}
