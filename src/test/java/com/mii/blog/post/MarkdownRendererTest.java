package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class MarkdownRendererTest {

  private static final Set<String> ELEMENTS =
      Set.of(
          "p",
          "br",
          "hr",
          "h1",
          "h2",
          "h3",
          "h4",
          "h5",
          "h6",
          "blockquote",
          "pre",
          "code",
          "em",
          "strong",
          "del",
          "ul",
          "ol",
          "li",
          "a",
          "img",
          "table",
          "thead",
          "tbody",
          "tr",
          "th",
          "td");
  private static final Map<String, Set<String>> ATTRIBUTES =
      Map.of(
          "a", Set.of("href", "title", "rel"),
          "img", Set.of("src", "alt", "title"),
          "code", Set.of("class"),
          "ol", Set.of("start"),
          "th", Set.of("align"),
          "td", Set.of("align"));

  private final MarkdownRenderer renderer = new MarkdownRenderer();

  static Stream<String> htmlPayloads() {
    return Stream.of(
        "<script>alert(1)</script>",
        "<ScRiPt SRC=//evil.example/x.js></sCrIpT>",
        "<img src=x onerror=alert(1)>",
        "<img src=\"x\" OnLoAd=\"alert(1)\">",
        "<svg/onload=alert(1)>",
        "<svg><script>alert(1)</script></svg>",
        "<math><mtext><table><mglyph><style><img src=x onerror=alert(1)>",
        "<noscript><p title=\"</noscript><img src=x onerror=alert(1)>\">",
        "<iframe src=\"javascript:alert(1)\"></iframe>",
        "<iframe srcdoc=\"<script>alert(1)</script>\"></iframe>",
        "<form action=\"https://evil.example\"><input name=password></form>",
        "<button formaction=\"javascript:alert(1)\">x</button>",
        "<a href=\"javascript:alert(1)\">x</a>",
        "<a href=\"JaVaScRiPt:alert(1)\">x</a>",
        "<a href=\"&#106;avascript:alert(1)\">x</a>",
        "<a href=\"&#x6A;&#x61;vascript&colon;alert(1)\">x</a>",
        "<a href=\"java&#x09;script:alert(1)\">x</a>",
        "<a href=\"java&#x0A;script:alert(1)\">x</a>",
        "<a href=\" &#14; javascript:alert(1)\">x</a>",
        "<a href=\"data:text/html;base64,PHNjcmlwdD4=\">x</a>",
        "<a href=\"vbscript:msgbox(1)\">x</a>",
        "<a href=\"//evil.example\">x</a>",
        "<a href=\"/\\evil.example\">x</a>",
        "<a href=\"\\\\evil.example\">x</a>",
        "<img src=\"data:image/svg+xml,<svg onload=alert(1)>\">",
        "<img src=\"mailto:a@example.com\">",
        "<img src=x srcset=\"javascript:alert(1)\">",
        "<p style=\"background:url(javascript:alert(1))\" id=x class=y>x</p>",
        "<code class=\"language-java evil\">x</code>",
        "<base href=\"https://evil.example/\">",
        "<meta http-equiv=refresh content=\"0;url=https://evil.example\">",
        "<link rel=stylesheet href=https://evil.example/x.css>",
        "<object data=\"javascript:alert(1)\"></object><embed src=x>",
        "<details open ontoggle=alert(1)>x</details>",
        "<style>body{display:none}</style>",
        "<!--<img src=\"--><img src=x onerror=alert(1)//\">",
        "<a href='x' target=_blank name=cookie>x</a>",
        "{{constructor.constructor('alert(1)')()}}");
  }

  static Stream<String> markdownPayloads() {
    return Stream.of(
        "[x](javascript:alert(1))",
        "[x](JAVASCRIPT:alert(1))",
        "[x](&#106;avascript:alert(1))",
        "[x](javascript&colon;alert(1))",
        "[x](java&#x09;script:alert(1))",
        "[x](<java\tscript:alert(1)>)",
        "[x](<  javascript:alert(1)>)",
        "[x](&#14;javascript:alert(1))",
        "[x](data:text/html,<script>alert(1)</script>)",
        "[x](vbscript:msgbox(1))",
        "[x](file:///etc/passwd)",
        "[x](//evil.example)",
        "[x](&#47;&#47;evil.example)",
        "![x](javascript:alert(1))",
        "![x](data:image/png;base64,AAAA)",
        "![x](//evil.example/a.png)",
        "![x](mailto:a@example.com)",
        "<javascript:alert(1)>",
        "[x]: javascript:alert(1)\n\n[x]",
        "[x](/a \"t\\\" onmouseover=\\\"alert(1)\")",
        "![\" onerror=\"alert(1)](/a.png)",
        "```\"><script>alert(1)</script>\ncode\n```",
        "``` x\" onmouseover=\"alert(1)\ncode\n```",
        "| <img src=x onerror=alert(1)> |\n|---|\n| <script>alert(1)</script> |",
        "[x](javascript&#58alert(1))",
        "[x](&#x6A&#x61vascript:alert(1))",
        "[x](jav&Tab;ascript:alert(1))",
        "[x](javascript&NewLine;:alert(1))",
        "[x](javascript%3Aalert(1))",
        "[x](java\u00adscript:alert(1))",
        "[x](mailto:javascript:alert(1))",
        "[x](https://a.example/\"onmouseover=\"alert(1))",
        "<https://a.example/\"onmouseover=\"alert(1)>",
        "www.example.com/\"onmouseover=\"alert(1)",
        "[x](https:\\\\evil.example)",
        "[x]\n\n[x]: <javascript:alert(1)>",
        "[x][y]\n\n[y]: javascript:alert(1)",
        "![x][y]\n\n[y]: data:image/svg+xml,<svg onload=alert(1)>",
        "```language-x y\nz\n```",
        "| a |\n|---|\n| x \"onmouseover=\"alert(1) |",
        "<a href=javascript&colon;alert(1)>x</a>",
        "<a/href=javascript:alert(1)>y</a>",
        "<img src=\"http://a.example/x.png\" srcset=\"javascript:alert(1)\">",
        "[x](javascript&#x3a;alert(1))",
        "[x](\u0001javascript:alert(1))",
        "[x](javascript:alert(1)\u0000)",
        "[x](\u00a0javascript:alert(1))",
        "[x](JaVaScRiPt&colon;alert(1))",
        "![x](http://a.example/a.png\"onerror=\"alert(1))",
        "[x](https://a.example/%0Ajavascript:alert(1))",
        "[x](javascript:alert(1)&#x0a;)",
        "[x](<javascript:alert(1)\n>)",
        "[x][]\n\n[x]: javascript:alert(1)",
        "[x]\n\n[X]: javascript:alert(1)",
        "[x](/\\/evil.example)",
        "[x](/%5Cevil.example)",
        "https://x.example/<script>alert(1)</script>",
        "http://x.example/&quot;onmouseover=alert(1)",
        "a@b.example<script>alert(1)</script>",
        "```java\"onmouseover=\"alert(1)\n```",
        "```language-java\"><img src=x onerror=alert(1)>\n```",
        "```language-java+#.- x\nz\n```",
        "| a |\n|:-- onmouseover=alert(1)|\n| b |",
        "1. a\n\n<ol start=\"1\" onclick=x>",
        "&lt;img src=x onerror=alert(1)&gt;",
        "&amp;lt;script&amp;gt;alert(1)&amp;lt;/script&amp;gt;");
  }

  @ParameterizedTest
  @MethodSource("htmlPayloads")
  void sanitizerAloneNeutralisesHostileHtml(String payload) {
    assertSafe(MarkdownRenderer.sanitize(payload));
  }

  @ParameterizedTest
  @MethodSource({"htmlPayloads", "markdownPayloads"})
  void renderedOutputIsSafe(String payload) {
    assertSafe(renderer.render(payload));
  }

  @Test
  void rawHtmlIsShownAsText() {
    Document page = Jsoup.parseBodyFragment(renderer.render("<b onclick=x>hi</b>"));

    assertThat(page.body().select("b")).isEmpty();
    assertThat(page.body().text()).contains("<b onclick=x>hi</b>");
  }

  @Test
  void keepsOrdinaryFormatting() {
    Document page =
        Jsoup.parseBodyFragment(
            renderer.render(
                """
                # Title

                *em* **strong** ~~gone~~ `code`

                > quote

                3. three

                ```java
                int a;
                ```

                | a | b |
                |:--|--:|
                | 1 | 2 |

                ---
                """));

    assertThat(page.select("h1").text()).isEqualTo("Title");
    assertThat(page.select("em, strong, del, p code, blockquote p, hr, table td")).hasSize(8);
    assertThat(page.select("ol").attr("start")).isEqualTo("3");
    assertThat(page.select("pre code").attr("class")).isEqualTo("language-java");
    assertThat(page.select("th").first().attr("align")).isEqualTo("left");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "https://example.com/a?b=1",
        "HTTP://example.com",
        "mailto:a@example.com",
        "/posts/one",
        "one/two:three",
        "#part",
        "?page=2"
      })
  void keepsAllowedLinks(String url) {
    Element link = Jsoup.parseBodyFragment(renderer.render("[x](" + url + ")")).selectFirst("a");

    assertThat(link.attr("href")).isEqualTo(url);
    assertThat(link.attr("rel").split(" "))
        .containsExactlyInAnyOrder("nofollow", "noopener", "noreferrer");
  }

  @Test
  void autolinksGetTheSameRel() {
    Element link =
        Jsoup.parseBodyFragment(renderer.render("see https://example.com now")).selectFirst("a");

    assertThat(link.attr("href")).isEqualTo("https://example.com");
    assertThat(link.attr("rel")).contains("nofollow");
  }

  @Test
  void keepsImages() {
    Element image =
        Jsoup.parseBodyFragment(renderer.render("![a cat](/media/cat.png \"Cat\")"))
            .selectFirst("img");

    assertThat(image.attr("src")).isEqualTo("/media/cat.png");
    assertThat(image.attr("alt")).isEqualTo("a cat");
    assertThat(image.attr("title")).isEqualTo("Cat");
  }

  static Stream<String> deeplyNested() {
    return Stream.of(
        ">".repeat(100_000),
        "> ".repeat(50_000) + "x",
        "- ".repeat(50_000) + "x",
        "[".repeat(100_000),
        "[".repeat(30_000) + "x" + "](/a)".repeat(10_000),
        "![".repeat(20_000) + "x" + "](/a)".repeat(10_000),
        "*a **a ".repeat(7_000) + "b" + " a** a*".repeat(7_000),
        "~~a ".repeat(10_000) + "b" + " a~~".repeat(10_000),
        "*".repeat(50_000) + "a" + "*".repeat(50_000),
        "`".repeat(100_000),
        "<".repeat(100_000),
        "[a](".repeat(25_000),
        "www.a.".repeat(16_000),
        "*![".repeat(16_000) + "](/a)*".repeat(8_000),
        "|a".repeat(5_000) + "\n" + "|-".repeat(5_000) + "\n" + "b\n".repeat(20_000));
  }

  @ParameterizedTest
  @MethodSource("deeplyNested")
  void survivesHostileNesting(String markdown) {
    assertTimeoutPreemptively(
        Duration.ofSeconds(10),
        () -> {
          try {
            assertThat(renderer.render(markdown)).isNotNull();
          } catch (MarkdownTooLargeException refused) {
            // A refusal is as good an answer as a page.
          }
        });
  }

  /** These took from tens of seconds to minutes while commonmark enforced the nesting limit. */
  @ParameterizedTest
  @ValueSource(ints = {35_000, 50_000})
  void rendersLongEmphasisRunsQuickly(int pairs) {
    String markdown = "*_".repeat(pairs) + "_*".repeat(pairs);

    assertTimeoutPreemptively(
        Duration.ofSeconds(10),
        () -> {
          try {
            assertThat(renderer.render(markdown)).isNotNull();
          } catch (MarkdownTooLargeException refused) {
            // A refusal is as good an answer as a page.
          }
        });
  }

  @Test
  void refusesFormattingNestedTooDeeply() {
    String markdown = "*a **a ".repeat(100) + "b" + " a** a*".repeat(100);

    assertThatThrownBy(() -> renderer.render(markdown))
        .isInstanceOf(MarkdownTooLargeException.class);
  }

  @Test
  void keepsModestNestingInsideDeepBlocks() {
    Document page = Jsoup.parseBodyFragment(renderer.render("> ".repeat(40) + "*a **b** c*"));

    assertThat(page.select("blockquote")).hasSize(40);
    assertThat(page.select("blockquote p em strong").text()).isEqualTo("b");
  }

  @Test
  void rendersALongOrdinaryPost() {
    String section =
        "## Part\n\nSome *text*, **more**, `a_b` and [a link](/x).\n\n- one\n- two\n\n";
    int sections = 100_000 / section.length();

    Document page = Jsoup.parseBodyFragment(renderer.render(section.repeat(sections)));

    assertThat(page.select("h2")).hasSize(sections);
    assertThat(page.select("li")).hasSize(2 * sections);
  }

  @Test
  void refusesMarkdownThatExpandsTooFar() {
    String markdown = "[a]: /" + "x".repeat(50_000) + "\n\n" + "[a] ".repeat(10_000);

    assertThatThrownBy(() -> renderer.render(markdown))
        .isInstanceOf(MarkdownTooLargeException.class);
  }

  /** Reads the HTML as a browser would and checks every element and attribute against the list. */
  private static void assertSafe(String html) {
    Document page = Jsoup.parseBodyFragment(html);
    assertThat(page.head().children()).isEmpty();
    for (Element element : page.body().select("*")) {
      if (element == page.body()) {
        continue;
      }
      assertThat(element.normalName()).isIn(ELEMENTS);
      for (Attribute attribute : element.attributes()) {
        assertThat(attribute.getKey())
            .isIn(ATTRIBUTES.getOrDefault(element.normalName(), Set.of()));
        if (attribute.getKey().equals("href") || attribute.getKey().equals("src")) {
          assertSafeUrl(attribute.getValue(), attribute.getKey().equals("href"));
        }
        if (attribute.getKey().equals("class")) {
          assertThat(attribute.getValue()).matches("language-[^\\s\"'<>]+");
        }
      }
    }
  }

  private static void assertSafeUrl(String url, boolean link) {
    assertThat(url).doesNotContainPattern("[\\x00-\\x20\\\\]").doesNotStartWith("//");
    if (url.matches("(?s)[^/?#]*:.*")) {
      List<String> schemes = link ? List.of("http", "https", "mailto") : List.of("http", "https");
      assertThat(url.substring(0, url.indexOf(':')).toLowerCase()).isIn(schemes);
    }
  }
}
