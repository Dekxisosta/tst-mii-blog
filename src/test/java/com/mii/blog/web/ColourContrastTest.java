package com.mii.blog.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * WCAG 2.2 contrast of the colour pairs in app.css, light and dark. --color-line is left out: it
 * only draws decorative separators, never the edge of a control.
 */
class ColourContrastTest {

  private static final double TEXT = 4.5;
  private static final double CONTROL = 3.0;

  private static final List<String> BACKGROUNDS = List.of("bg", "surface");
  private static final List<String> TEXT_COLOURS =
      List.of("text", "muted", "accent", "accent-hover", "danger", "success", "warning");
  // Input and button edges, the focus outline, and the borders that mark alerts.
  private static final List<String> CONTROL_COLOURS =
      List.of("control", "accent", "accent-hover", "danger", "success", "text");

  @Test
  void everyColourPairHasEnoughContrast() throws IOException {
    String css = Files.readString(Path.of("src/main/resources/static/css/app.css"));
    int dark = css.indexOf("@media (prefers-color-scheme: dark)");
    Map<String, int[]> light = colours(css.substring(0, dark));
    Map<String, int[]> darkColours = colours(css.substring(dark));
    assertThat(darkColours.keySet()).isEqualTo(light.keySet());
    double busy = busyOpacity(css);

    List<String> failures = new ArrayList<>();
    for (var theme : Map.of("light", light, "dark", darkColours).entrySet()) {
      Map<String, int[]> c = theme.getValue();
      String name = theme.getKey();
      for (String background : BACKGROUNDS) {
        for (String text : TEXT_COLOURS) {
          check(failures, name, text, c.get(text), background, c.get(background), TEXT);
        }
        for (String edge : CONTROL_COLOURS) {
          check(failures, name, edge, c.get(edge), background, c.get(background), CONTROL);
        }
      }
      for (String accent : List.of("accent", "accent-hover")) {
        check(failures, name, "on-accent", c.get("on-accent"), accent, c.get(accent), TEXT);
      }
      // A busy button is faded but still in use, so its label must stay readable.
      int[] page = c.get("bg");
      check(
          failures,
          name,
          "busy label",
          blend(c.get("on-accent"), page, busy),
          "busy button",
          blend(c.get("accent"), page, busy),
          TEXT);
      for (String text : List.of("text", "danger")) {
        check(failures, name, "busy " + text, blend(c.get(text), page, busy), "bg", page, TEXT);
      }
    }
    assertThat(failures).isEmpty();
  }

  private static Map<String, int[]> colours(String css) {
    var matcher = Pattern.compile("--color-([a-z-]+): #([0-9a-f]{6});").matcher(css);
    Map<String, int[]> colours = new HashMap<>();
    while (matcher.find()) {
      int rgb = Integer.parseInt(matcher.group(2), 16);
      // The first definition wins, so the light block is not overwritten by the dark one.
      colours.putIfAbsent(matcher.group(1), new int[] {rgb >> 16, rgb >> 8 & 255, rgb & 255});
    }
    return colours;
  }

  private static double busyOpacity(String css) {
    var matcher = Pattern.compile("\\.htmx-request \\.btn \\{[^}]*opacity: ([0-9.]+)").matcher(css);
    assertThat(matcher.find()).isTrue();
    return Double.parseDouble(matcher.group(1));
  }

  private static int[] blend(int[] colour, int[] behind, double opacity) {
    int[] result = new int[3];
    for (int i = 0; i < 3; i++) {
      result[i] = (int) Math.round(colour[i] * opacity + behind[i] * (1 - opacity));
    }
    return result;
  }

  private static void check(
      List<String> failures,
      String theme,
      String front,
      int[] frontColour,
      String back,
      int[] backColour,
      double minimum) {
    double a = luminance(frontColour);
    double b = luminance(backColour);
    double ratio = (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    if (ratio < minimum) {
      failures.add("%s: %s on %s is %.2f".formatted(theme, front, back, ratio));
    }
  }

  private static double luminance(int[] rgb) {
    double[] linear = new double[3];
    for (int i = 0; i < 3; i++) {
      double v = rgb[i] / 255.0;
      linear[i] = v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }
    return 0.2126 * linear[0] + 0.7152 * linear[1] + 0.0722 * linear[2];
  }
}
