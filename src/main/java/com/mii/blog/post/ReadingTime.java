package com.mii.blog.post;

import java.util.Arrays;
import java.util.regex.Pattern;
import org.springframework.web.util.HtmlUtils;

/** How long a post takes to read, from the text a reader sees. */
public final class ReadingTime {

  private static final int WORDS_PER_MINUTE = 200;

  private static final Pattern COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);
  // These sit inside a word; every other tag separates two words.
  private static final Pattern INLINE_TAG = Pattern.compile("</?(?:a|code|del|em|strong)\\b[^>]*>");
  private static final Pattern TAG = Pattern.compile("<[^>]*>");
  private static final Pattern BLANKS = Pattern.compile("(?U)\\s+");
  private static final Pattern LETTER_OR_DIGIT = Pattern.compile("[\\p{L}\\p{N}]");

  private ReadingTime() {}

  /**
   * @param html sanitized HTML, where {@code <} only ever opens a tag
   * @return whole minutes at 200 words a minute, rounded up, at least 1
   */
  public static int minutes(String html) {
    String text = COMMENT.matcher(html).replaceAll("");
    text = INLINE_TAG.matcher(text).replaceAll("");
    text = HtmlUtils.htmlUnescape(TAG.matcher(text).replaceAll(" "));
    long words =
        Arrays.stream(BLANKS.split(text))
            .filter(word -> LETTER_OR_DIGIT.matcher(word).find())
            .count();
    return (int) Math.max(1, Math.ceilDiv(words, WORDS_PER_MINUTE));
  }
}
