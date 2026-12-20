package com.mii.blog.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.support.PostgresTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProfileApiTest extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private PasswordEncoder passwords;

  @Test
  void showsTheCallersAccount() throws Exception {
    user("profile_me");

    mvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer("profile_me")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("profile_me"))
        .andExpect(jsonPath("$.email").value("profile_me@example.com"))
        .andExpect(jsonPath("$.displayName").value("profile_me"))
        .andExpect(jsonPath("$.role").value("USER"))
        .andExpect(jsonPath("$.passwordHash").doesNotExist());
  }

  @Test
  void replacesTheProfileAndNothingElse() throws Exception {
    User user = user("profile_put");
    String token = bearer("profile_put");

    update(token, "{\"displayName\":\"  Ada L.  \",\"bio\":\"One\\r\\nTwo\",\"role\":\"ADMIN\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.displayName").value("Ada L."))
        .andExpect(jsonPath("$.bio").value("One\nTwo"))
        .andExpect(jsonPath("$.role").value("USER"));

    update(token, "{\"displayName\":\"Ada\"}").andExpect(status().isOk());

    assertThat(users.findById(user.getId()).orElseThrow())
        .returns("Ada", User::getDisplayName)
        .returns(null, User::getBio)
        .returns(Role.USER, User::getRole);
  }

  @Test
  void acceptsTheLongestValues() throws Exception {
    user("profile_max");

    update(bearer("profile_max"), body("n".repeat(80), "b".repeat(500))).andExpect(status().isOk());
  }

  static String[][] invalidProfiles() {
    return new String[][] {
      {"{\"bio\":\"x\"}", "displayName"},
      {body(" ", ""), "displayName"},
      {body("n".repeat(81), ""), "displayName"},
      {body("a\\u0000b", ""), "displayName"},
      {body("Ada", "b".repeat(501)), "bio"},
      {body("Ada", "a\\u0000b"), "bio"}
    };
  }

  @ParameterizedTest
  @MethodSource("invalidProfiles")
  void rejectsInvalidValues(String body, String field) throws Exception {
    user("profile_bad");

    update(bearer("profile_bad"), body)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:validation"))
        .andExpect(jsonPath("$.errors[0].field").value(field));
  }

  @Test
  void needsASignIn() throws Exception {
    mvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized());
    mvc.perform(
            put("/api/v1/users/me")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body("Ada", "")))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void showsAnyoneThePublicProfileWithoutPrivateFields() throws Exception {
    User user = user("profile_public");
    user.setBio("<script>alert(1)</script>");
    users.saveAndFlush(user);

    mvc.perform(get("/api/v1/users/Profile_Public"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("profile_public"))
        .andExpect(jsonPath("$.bio").value("<script>alert(1)</script>"))
        .andExpect(jsonPath("$.createdAt").exists())
        .andExpect(jsonPath("$.length()").value(4));
  }

  @ParameterizedTest
  @ValueSource(strings = {"profile_nobody", "profile_new", "profile_off"})
  void hidesUnknownUnverifiedAndDeactivatedAccounts(String username) throws Exception {
    User unverified = user("profile_new");
    unverified.setEmailVerified(false);
    User deactivated = user("profile_off");
    deactivated.setEnabled(false);
    users.flush();

    mvc.perform(get("/api/v1/users/" + username))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:user-not-found"));
  }

  private static String body(String displayName, String bio) {
    return "{\"displayName\":\"%s\",\"bio\":\"%s\"}".formatted(displayName, bio);
  }

  private ResultActions update(String token, String body) throws Exception {
    return mvc.perform(
        put("/api/v1/users/me")
            .header(HttpHeaders.AUTHORIZATION, token)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  private String bearer(String login) throws Exception {
    String tokens =
        mvc.perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"login\":\"%s\",\"password\":\"%s\"}".formatted(login, PASSWORD)))
            .andReturn()
            .getResponse()
            .getContentAsString();
    return "Bearer " + JsonPath.<String>read(tokens, "$.accessToken");
  }

  private User user(String name) {
    User user = new User(name, name + "@example.com", passwords.encode(PASSWORD));
    user.setEmailVerified(true);
    return users.saveAndFlush(user);
  }
}
