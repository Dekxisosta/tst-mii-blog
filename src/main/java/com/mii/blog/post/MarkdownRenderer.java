package com.mii.blog.post;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.commonmark.Extension;
import org.commonmark.ext.autolink.AutolinkExtension;
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;
import org.springframework.stereotype.Component;

/**
 * Turns an author's Markdown into HTML that is safe to show to any reader. Raw HTML in the source
 * is escaped, and the result still goes through an allow-list sanitizer.
 */
@Component
public class MarkdownRenderer {

  /** Far above what a written post nests, far below what exhausts the stack. */
  private static final int MAX_BLOCK_NESTING = 50;

  /** Levels of the whole document tree: the blocks and the formatting inside them. */
  private static final int MAX_DEPTH = 100;

  /** Reference links repeat their target, so a small source could otherwise grow without bound. */
  static final int MAX_HTML_LENGTH = 1_000_000;

  private static final Set<String> LINK_SCHEMES = Set.of("http", "https", "mailto");
  private static final Set<String> IMAGE_SCHEMES = Set.of("http", "https");
  private static final Pattern SCHEME_END = Pattern.compile("[:/?#]");

  private static final PolicyFactory POLICY =
      new HtmlPolicyBuilder()
          .allowElements("p", "br", "hr", "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "pre")
          .allowElements("code", "em", "strong", "del", "ul", "ol", "li", "a", "img")
          .allowElements("table", "thead", "tbody", "tr", "th", "td")
          .allowUrlProtocols("http", "https", "mailto")
          .allowAttributes("href")
          .matching((element, attribute, url) -> safeUrl(url, LINK_SCHEMES))
          .onElements("a")
          .allowAttributes("src")
          .matching((element, attribute, url) -> safeUrl(url, IMAGE_SCHEMES))
          .onElements("img")
          .allowAttributes("title")
          .onElements("a", "img")
          .allowAttributes("alt")
          .onElements("img")
          .allowAttributes("class")
          .matching(Pattern.compile("language-[A-Za-z0-9_+#.-]{1,40}"))
          .onElements("code")
          .allowAttributes("start")
          .matching(Pattern.compile("[0-9]{1,9}"))
          .onElements("ol")
          .allowAttributes("align")
          .matching(Pattern.compile("left|center|right"))
          .onElements("th", "td")
          .requireRelsOnLinks("nofollow", "noopener", "noreferrer")
          .toFactory();

  private final Parser parser;
  private final HtmlRenderer renderer;

  public MarkdownRenderer() {
    List<Extension> extensions =
        List.of(
            TablesExtension.create(), StrikethroughExtension.create(), AutolinkExtension.create());
    // commonmark's own inline nesting limit is switched off, which only MAX_VALUE does: once a
    // limit is reached it walks the sibling nodes again for every further delimiter, and emphasis
    // runs then take up to a minute. The depth is checked afterwards instead, by a post-processor
    // that has to come before the extensions' recursive ones.
    parser =
        Parser.builder()
            .postProcessor(MarkdownRenderer::requireShallow)
            .extensions(extensions)
            .maxOpenBlockParsers(MAX_BLOCK_NESTING)
            .maxInlineNesting(Integer.MAX_VALUE)
            .build();
    renderer =
        HtmlRenderer.builder()
            .extensions(extensions)
            .escapeHtml(true)
            .percentEncodeUrls(true)
            .build();
  }

  /**
   * @throws MarkdownTooLargeException when formatting is nested too deeply, a table has too many
   *     cells or the HTML would pass {@link #MAX_HTML_LENGTH}
   */
  public String render(String markdown) {
    BoundedHtml html = new BoundedHtml();
    renderer.render(parse(markdown), html);
    return sanitize(html.text.toString());
  }

  private Node parse(String markdown) {
    try {
      return parser.parse(markdown);
    } catch (IllegalArgumentException tooManyCells) {
      // The only limit the parser reports by throwing.
      throw new MarkdownTooLargeException();
    }
  }

  /** Walks the tree without recursion, because it may be deeper than the stack allows. */
  private static Node requireShallow(Node document) {
    Node node = document;
    int depth = 0;
    while (node != null) {
      if (node.getFirstChild() != null) {
        node = node.getFirstChild();
        if (++depth > MAX_DEPTH) {
          throw new MarkdownTooLargeException();
        }
        continue;
      }
      while (node != document && node.getNext() == null) {
        node = node.getParent();
        depth--;
      }
      node = node == document ? null : node.getNext();
    }
    return document;
  }

  static String sanitize(String html) {
    return POLICY.sanitize(html);
  }

  /**
   * Returns the URL when it is relative or uses one of the schemes, otherwise null. Browsers drop
   * some blanks and control characters and read a backslash as a slash, so those are refused rather
   * than interpreted. A protocol-relative URL leaves the site without saying so: refused too.
   */
  private static String safeUrl(String url, Set<String> schemes) {
    boolean disguised =
        url.chars().anyMatch(c -> c <= ' ' || c == '\\' || Character.isISOControl(c));
    if (disguised || url.startsWith("//")) {
      return null;
    }
    var end = SCHEME_END.matcher(url);
    if (end.find() && url.charAt(end.start()) == ':') {
      String scheme = url.substring(0, end.start()).toLowerCase(Locale.ROOT);
      return schemes.contains(scheme) ? url : null;
    }
    return url;
  }

  /** Stops the renderer as soon as its output is too long. */
  private static final class BoundedHtml implements Appendable {

    private final StringBuilder text = new StringBuilder();

    @Override
    public Appendable append(CharSequence part) {
      requireRoomFor(part.length());
      text.append(part);
      return this;
    }

    @Override
    public Appendable append(CharSequence part, int start, int end) {
      requireRoomFor(end - start);
      text.append(part, start, end);
      return this;
    }

    @Override
    public Appendable append(char c) {
      requireRoomFor(1);
      text.append(c);
      return this;
    }

    private void requireRoomFor(int length) {
      if (text.length() + length > MAX_HTML_LENGTH) {
        throw new MarkdownTooLargeException();
      }
    }
  }
}
