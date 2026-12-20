package com.mii.blog.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Renders the templates with sample data. Each page is also written to target/preview, so it can be
 * opened in a browser without running the app.
 */
@WebMvcTest(controllers = TemplateRenderingTest.PreviewController.class)
@Import({TemplateRenderingTest.PreviewController.class, TemplateRenderingTest.OpenSecurity.class})
class TemplateRenderingTest {

  @Autowired private MockMvc mvc;

  @Test
  void errorPagesExplainTheStatus() throws Exception {
    assertThat(render("error-403", get("/preview/error-403"))).contains("Access denied");
    assertThat(render("error-404", get("/preview/error-404"))).contains("Page not found");
    assertThat(render("error-500", get("/preview/error-500")))
        .contains("Something went wrong", "htmx-config", ">Log in</a>")
        .doesNotContain(">Users</a>", "style=");
  }

  @Test
  void navigationFollowsTheSignedInUser() throws Exception {
    String html = render("error-admin", get("/preview/error-404").with(user("ada").roles("ADMIN")));

    assertThat(html).contains(">Users</a>", ">Log out</button>", "name=\"_csrf\"");
    assertThat(html).doesNotContain(">Register</a>");
  }

  private String render(String name, MockHttpServletRequestBuilder request) throws Exception {
    String html = mvc.perform(request).andReturn().getResponse().getContentAsString();
    assertThat(html).contains("<main id=\"main\"", "</html>");
    writePreview(name, html);
    return html;
  }

  private static void writePreview(String name, String html) throws IOException {
    Path folder = Files.createDirectories(Path.of("target", "preview"));
    Files.copy(
        Path.of("src/main/resources/static/css/app.css"),
        folder.resolve("app.css"),
        StandardCopyOption.REPLACE_EXISTING);
    Files.writeString(
        folder.resolve(name + ".html"),
        html.replace("\"/css/app.css\"", "\"app.css\""),
        StandardCharsets.UTF_8);
  }

  @TestConfiguration
  static class OpenSecurity {

    @Bean
    SecurityFilterChain previewChain(HttpSecurity http) {
      return http.authorizeHttpRequests(requests -> requests.anyRequest().permitAll()).build();
    }
  }

  @Controller
  static class PreviewController {

    @GetMapping("/preview/error-{status}")
    String error(@PathVariable int status, Model model) {
      model.addAttribute("status", status);
      return "error";
    }
  }
}
