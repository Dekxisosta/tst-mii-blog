package com.mii.blog.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.Role;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * The role matrix of M1 (spec sections 2 and 7.2, contracts.md): what each role may reach on the
 * API and on the web pages. A refused request must also leave the data as it was.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RoleMatrixTest extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";
  private static final String PROFILE = "{\"displayName\":\"Matrix\",\"bio\":\"\"}";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private PasswordEncoder passwords;

  @ParameterizedTest
  @EnumSource(Role.class)
  void apiLetsEverySignedInRoleUseItsOwnProfile(Role role) throws Exception {
    User me = user(role);
    String bearer = "Bearer " + accessToken(me);

    mvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.role").value(role.name()));
    mvc.perform(
            put("/api/v1/users/me")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(PROFILE))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.displayName").value("Matrix"))
        .andExpect(jsonPath("$.role").value(role.name()));
    mvc.perform(get("/api/v1/users/" + me.getUsername())).andExpect(status().isOk());
  }

  @ParameterizedTest
  @EnumSource(Role.class)
  void apiLetsOnlyAdminsListAndChangeAccounts(Role role) throws Exception {
    String bearer = "Bearer " + accessToken(user(role));
    User target = user(Role.USER);
    boolean admin = role == Role.ADMIN;

    mvc.perform(get("/api/v1/admin/users").header(HttpHeaders.AUTHORIZATION, bearer))
        .andExpect(admin ? status().isOk() : status().isForbidden());
    mvc.perform(
            patch("/api/v1/admin/users/" + target.getId())
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"AUTHOR\"}"))
        .andExpect(admin ? status().isOk() : status().isForbidden());

    assertThat(users.findById(target.getId()).orElseThrow().getRole())
        .isEqualTo(admin ? Role.AUTHOR : Role.USER);
  }

  @Test
  void apiAsksAnonymousVisitorsToSignInAndChangesNothing() throws Exception {
    User target = user(Role.USER);

    mvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized());
    mvc.perform(put("/api/v1/users/me").contentType(MediaType.APPLICATION_JSON).content(PROFILE))
        .andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/admin/users")).andExpect(status().isUnauthorized());
    mvc.perform(
            patch("/api/v1/admin/users/" + target.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"AUTHOR\"}"))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            post("/api/v1/auth/logout")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"unused\"}"))
        .andExpect(status().isUnauthorized());

    // The public profile is open to anyone, and only the admin change was refused.
    mvc.perform(get("/api/v1/users/" + target.getUsername())).andExpect(status().isOk());
    assertThat(users.findById(target.getId()).orElseThrow().getRole()).isEqualTo(Role.USER);
  }

  @ParameterizedTest
  @EnumSource(Role.class)
  void webLetsEverySignedInRoleUseItsOwnProfile(Role role) throws Exception {
    MockHttpSession session = session(user(role));

    mvc.perform(get("/profile").session(session)).andExpect(status().isOk());
    mvc.perform(
            post("/profile")
                .session(session)
                .with(csrf())
                .param("displayName", "Matrix")
                .param("bio", ""))
        .andExpect(redirectedUrl("/profile"));
  }

  @ParameterizedTest
  @EnumSource(Role.class)
  void webLetsOnlyAdminsListAndChangeAccounts(Role role) throws Exception {
    MockHttpSession session = session(user(role));
    User target = user(Role.USER);
    boolean admin = role == Role.ADMIN;

    mvc.perform(get("/admin/users").session(session))
        .andExpect(admin ? status().isOk() : status().isForbidden());
    mvc.perform(
            post("/admin/users/{id}", target.getId())
                .session(session)
                .with(csrf())
                .param("role", "AUTHOR"))
        .andExpect(admin ? redirectedUrl("/admin/users?page=0") : status().isForbidden());

    assertThat(users.findById(target.getId()).orElseThrow().getRole())
        .isEqualTo(admin ? Role.AUTHOR : Role.USER);
  }

  @Test
  void webSendsVisitorsToSignInAndChangesNothing() throws Exception {
    User target = user(Role.USER);

    mvc.perform(get("/profile")).andExpect(redirectedUrl("/login"));
    mvc.perform(post("/profile").with(csrf()).param("displayName", "Matrix"))
        .andExpect(redirectedUrl("/login"));
    mvc.perform(get("/admin/users")).andExpect(redirectedUrl("/login"));
    mvc.perform(post("/admin/users/{id}", target.getId()).with(csrf()).param("role", "AUTHOR"))
        .andExpect(redirectedUrl("/login"));

    assertThat(users.findById(target.getId()).orElseThrow().getRole()).isEqualTo(Role.USER);
  }

  /**
   * A bad value is a client error or a plain redirect, never a server error, and changes nothing.
   */
  @ParameterizedTest
  @CsvSource({"role, SUPERUSER", "enabled, maybe"})
  void webAdminFormRefusesBadValuesWithoutChangingAnything(String field, String value)
      throws Exception {
    MockHttpSession session = session(user(Role.ADMIN));
    User target = user(Role.USER);

    answered(
        post("/admin/users/{id}", target.getId())
            .session(session)
            .with(csrf())
            .param(field.trim(), value.trim()));

    User reloaded = users.findById(target.getId()).orElseThrow();
    assertThat(reloaded.getRole()).isEqualTo(Role.USER);
    assertThat(reloaded.isEnabled()).isTrue();
  }

  @Test
  void webAdminFormRefusesAnUnknownIdWithoutAServerError() throws Exception {
    MockHttpSession session = session(user(Role.ADMIN));

    answered(
        post("/admin/users/not-an-id").session(session).with(csrf()).param("enabled", "false"));
  }

  private void answered(MockHttpServletRequestBuilder request) throws Exception {
    mvc.perform(request).andExpect(r -> assertThat(r.getResponse().getStatus()).isLessThan(500));
  }

  private String accessToken(User user) throws Exception {
    String body =
        mvc.perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"login\":\"%s\",\"password\":\"%s\"}"
                            .formatted(user.getUsername(), PASSWORD)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$.accessToken");
  }

  private MockHttpSession session(User user) throws Exception {
    return (MockHttpSession)
        mvc.perform(
                post("/login")
                    .param("login", user.getUsername())
                    .param("password", PASSWORD)
                    .with(csrf()))
            .andExpect(redirectedUrl("/"))
            .andReturn()
            .getRequest()
            .getSession(false);
  }

  private User user(Role role) {
    String name =
        "matrix_"
            + UUID.randomUUID().toString().substring(0, 8)
            + "_"
            + role.name().toLowerCase(Locale.ROOT);
    User user = new User(name, name + "@example.com", passwords.encode(PASSWORD));
    user.setRole(role);
    user.setEmailVerified(true);
    user.setEnabled(true);
    return users.saveAndFlush(user);
  }
}
