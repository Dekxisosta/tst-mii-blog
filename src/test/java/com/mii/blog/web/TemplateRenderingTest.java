package com.mii.blog.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.user.Role;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.ui.Model;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Renders the templates with sample data. Each page is also written to target/preview, so it can be
 * opened in a browser without running the app.
 */
@WebMvcTest(
    controllers = TemplateRenderingTest.PreviewController.class,
    // The slice would pick up the token converter, but not the services it needs.
    excludeFilters =
        @ComponentScan.Filter(
            type = FilterType.REGEX,
            pattern = "com\\.mii\\.blog\\.security\\..*"))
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

  @Test
  void accountPagesPostToTheirTargetsWithCsrf() throws Exception {
    assertForm("register", "/register", "username", "email", "password");
    assertForm("login", "/login", "login", "password");
    assertForm("verify-email", "/verify-email", "token");
    assertForm("forgot-password", "/forgot-password", "email");
    assertForm("reset-password", "/reset-password", "token", "password");
  }

  @Test
  void accountMessagePagesRender() throws Exception {
    assertThat(page("check-email")).contains("ada@example.com");
    assertThat(page("forgot-password-sent")).contains("30 minutes");
    assertThat(page("verify-email-result")).contains("Email confirmed");
    assertThat(render("verify-email-failed", get("/preview/verify-email-result?fail=true")))
        .contains("Link not valid");
    assertThat(render("reset-password-invalid", get("/preview/reset-password?fail=true")))
        .contains("Request a new link")
        .doesNotContain("type=\"password\"");
    assertThat(render("login-failed", get("/preview/login?error")))
        .contains("Wrong email, username or password.")
        .doesNotContain("You are logged out.");
    assertThat(page("login")).doesNotContain("class=\"alert");
  }

  @Test
  void fieldErrorsAreLinkedAndPasswordsAreNotEchoed() throws Exception {
    String html = render("register-errors", get("/preview/register?fail=true"));

    assertThat(html)
        .contains("href=\"#username\"", "id=\"username-error\"", "aria-invalid=\"true\"")
        .contains("aria-describedby=\"username-hint username-error\"", "value=\"ada\"")
        .doesNotContain("hunter2");
  }

  @Test
  void profileShowsTheAccountAndItsForm() throws Exception {
    String html = render("profile", get("/preview/profile").with(user("ada").roles("USER")));

    assertThat(html)
        .contains("action=\"/profile\"", "name=\"_csrf\"", "name=\"displayName\"")
        .contains("name=\"bio\"", "ada@example.com", "2 Mar 2026", ">Writes about engines.<");
  }

  @Test
  void userListOffersChangesForEveryoneButYourself() throws Exception {
    var admin = user("ada").roles("ADMIN");
    String html = render("users", get("/preview/users").with(admin));

    assertThat(html)
        .contains("This is you", "Deactivate", "Activate", "Page 1 of 3")
        .contains("action=\"/admin/users/" + USERS.get(1).id() + "?page=0\"")
        .contains("name=\"role\"", "name=\"enabled\"", "name=\"_csrf\"")
        .containsOnlyOnce(">Unverified<")
        .containsOnlyOnce("class=\"alert")
        .doesNotContain("action=\"/admin/users/" + USERS.get(0).id());
    assertThat(render("users-empty", get("/preview/users?fail=true").with(admin)))
        .contains("No users to show.")
        .doesNotContain("<table", "class=\"alert");
  }

  @Test
  void errorSummaryNamesTheFieldAndLinksToIt() throws Exception {
    assertThat(render("register-errors", get("/preview/register?fail=true")))
        .contains("<a href=\"#username\">Username: This username is taken</a>")
        .contains("<a href=\"#password\">Password: Use at least 12 characters</a>")
        .contains("<span>Registration is closed</span>");
    assertThat(render("reset-password-errors", get("/preview/reset-password?errors=true")))
        .contains("<a href=\"#password\">New password: must not be blank</a>")
        .contains("<span>Must not be blank</span>")
        .doesNotContain("href=\"#token\"");
    assertThat(render("forgot-password-errors", get("/preview/forgot-password?errors=true")))
        .contains("<a href=\"#email\">Email: must not be blank</a>");
    assertThat(
            render(
                "profile-errors",
                get("/preview/profile?errors=true").with(user("ada").roles("USER"))))
        .contains("<a href=\"#displayName\">Display name: must not be blank</a>")
        .contains("<a href=\"#bio\">Bio: must not be blank</a>");
  }

  @Test
  void errorsFollowTheFormAndStartWithACapitalWhenAlone() throws Exception {
    String html =
        render(
            "profile-errors", get("/preview/profile?errors=true").with(user("ada").roles("USER")));

    // The preview rejects bio first.
    assertThat(html.indexOf("Display name: must not be blank"))
        .isPositive()
        .isLessThan(html.indexOf("Bio: must not be blank"));
    assertThat(html).contains(">Must not be blank</span>");
  }

  @Test
  void pagesDeclareTheIcon() throws Exception {
    assertThat(page("login")).contains("href=\"/favicon.svg\"");
    mvc.perform(get("/favicon.svg")).andExpect(status().isOk());
  }

  /** Layout is checked by opening these in a browser at 320 px. */
  @Test
  void pagesRenderTheLongestValues() throws Exception {
    var admin = user("ada").roles("ADMIN");
    for (String view : List.of("profile", "users", "check-email")) {
      assertThat(render("long-" + view, get("/preview/long/" + view).with(admin)))
          .contains(LONGEST.email());
    }
    assertThat(LONGEST.email()).hasSize(254);
  }

  private void assertForm(String page, String action, String... fields) throws Exception {
    String html = page(page);
    assertThat(html).contains("action=\"" + action + "\"", "name=\"_csrf\"");
    for (String field : fields) {
      assertThat(html).contains("name=\"" + field + "\"");
    }
  }

  private String page(String view) throws Exception {
    return render(view, get("/preview/" + view));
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

    @GetMapping("/preview/profile")
    String profile(@RequestParam(defaultValue = "false") boolean errors, Model model) {
      model.addAttribute("profile", USERS.get(0));
      var form = new ProfileForm("Ada Lovelace", "Writes about engines.");
      model.addAttribute("profileForm", form);
      if (errors) {
        blank(model, "profileForm", form, "bio", "displayName");
      }
      return "account/profile";
    }

    @GetMapping("/preview/users")
    String users(@RequestParam(defaultValue = "false") boolean fail, Model model) {
      model.addAttribute("users", new UserPage(fail ? List.of() : USERS, 0, fail ? 0 : 3));
      model.addAttribute("currentUserId", USERS.get(0).id());
      model.addAttribute("roles", Role.values());
      model.addAttribute("successMessage", fail ? null : "Changes saved.");
      return "admin/users";
    }

    @GetMapping("/preview/long/{view}")
    String longValues(@PathVariable String view, Model model) {
      model.addAttribute("email", LONGEST.email());
      model.addAttribute("profile", LONGEST);
      model.addAttribute("profileForm", new ProfileForm(LONGEST.displayName(), "b".repeat(500)));
      model.addAttribute("users", new UserPage(List.of(LONGEST), 0, 1));
      model.addAttribute("currentUserId", USERS.get(0).id());
      model.addAttribute("roles", Role.values());
      return (view.equals("users") ? "admin/" : "account/") + view;
    }

    @GetMapping("/preview/{view}")
    String account(
        @PathVariable String view,
        @RequestParam(defaultValue = "false") boolean fail,
        @RequestParam(defaultValue = "false") boolean errors,
        Model model) {
      model.addAttribute("email", "ada@example.com");
      model.addAttribute("verified", !fail);
      model.addAttribute("verifyEmailForm", new TokenForm("sample-token"));
      model.addAttribute("forgotPasswordForm", new EmailForm(""));
      model.addAttribute("resetPasswordForm", new ResetForm("sample-token", ""));
      model.addAttribute("invalidToken", fail);
      var register = new RegisterForm(fail ? "ada" : "", "", fail ? "hunter2" : "");
      model.addAttribute("registerForm", register);
      if (fail) {
        var result = new BeanPropertyBindingResult(register, "registerForm");
        result.rejectValue("username", "taken", "This username is taken");
        result.rejectValue("password", "short", "Use at least 12 characters");
        result.reject("closed", "Registration is closed");
        model.addAttribute(BindingResult.MODEL_KEY_PREFIX + "registerForm", result);
      }
      if (errors) {
        blank(
            model,
            "resetPasswordForm",
            model.getAttribute("resetPasswordForm"),
            "token",
            "password");
        blank(model, "forgotPasswordForm", model.getAttribute("forgotPasswordForm"), "email");
      }
      return "account/" + view;
    }

    private static void blank(Model model, String name, Object form, String... fields) {
      var result = new BeanPropertyBindingResult(form, name);
      for (String field : fields) {
        result.rejectValue(field, "blank", "must not be blank");
      }
      model.addAttribute(BindingResult.MODEL_KEY_PREFIX + name, result);
    }
  }

  record RegisterForm(String username, String email, String password) {}

  record TokenForm(String token) {}

  record EmailForm(String email) {}

  record ResetForm(String token, String password) {}

  record ProfileForm(String displayName, String bio) {}

  record UserRow(
      UUID id,
      String username,
      String email,
      String displayName,
      Role role,
      boolean enabled,
      boolean emailVerified,
      Instant createdAt) {}

  record UserPage(List<UserRow> content, int page, int totalPages) {}

  private static final List<UserRow> USERS =
      List.of(
          row("ada", "Ada Lovelace", Role.ADMIN, true, true),
          row("grace", "Grace Hopper", Role.EDITOR, true, true),
          row("new_reader_with_long_name_123", "A reader", Role.USER, true, false),
          row("linus", "Linus", Role.AUTHOR, false, true));

  private static final UserRow LONGEST =
      new UserRow(
          UUID.nameUUIDFromBytes("longest".getBytes(StandardCharsets.UTF_8)),
          "u".repeat(30),
          "e".repeat(64) + "@" + ("d".repeat(61) + ".").repeat(3) + "com",
          "N".repeat(80),
          Role.AUTHOR,
          true,
          false,
          Instant.parse("2026-03-02T12:00:00Z"));

  private static UserRow row(
      String username, String displayName, Role role, boolean enabled, boolean verified) {
    return new UserRow(
        UUID.nameUUIDFromBytes(username.getBytes(StandardCharsets.UTF_8)),
        username,
        username + "@example.com",
        displayName,
        role,
        enabled,
        verified,
        Instant.parse("2026-03-02T12:00:00Z"));
  }
}
