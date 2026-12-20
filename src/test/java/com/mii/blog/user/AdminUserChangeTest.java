package com.mii.blog.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.admin.AuditAction;
import com.mii.blog.admin.AuditLog;
import com.mii.blog.support.PostgresTest;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Not transactional: what matters is what each request commits. */
@SpringBootTest
@AutoConfigureMockMvc
class AdminUserChangeTest extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private PasswordEncoder passwords;
  @Autowired private UserAdminService service;
  @Autowired private AuditLog audit;

  /** Stands in for the principal, of which only the id is read here. */
  public record Caller(UUID id) {
    public UUID getId() {
      return id;
    }
  }

  @AfterEach
  void signOut() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void changesRoleAndStatusAndRecordsBoth() throws Exception {
    String admin = accessToken(user(Role.ADMIN));
    User target = user(Role.USER);

    change(admin, target.getId(), "{\"role\":\"EDITOR\",\"enabled\":false}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.role").value("EDITOR"))
        .andExpect(jsonPath("$.enabled").value(false));

    assertThat(audit.actionsOn(target.getId()))
        .containsExactlyInAnyOrder(
            AuditAction.USER_ROLE_CHANGED_TO_EDITOR, AuditAction.USER_DEACTIVATED);
  }

  @Test
  void recordsNothingWhenNothingChanges() throws Exception {
    String admin = accessToken(user(Role.ADMIN));
    User target = user(Role.AUTHOR);

    change(admin, target.getId(), "{\"role\":\"AUTHOR\",\"enabled\":true}")
        .andExpect(status().isOk());

    assertThat(audit.actionsOn(target.getId())).isEmpty();
  }

  @Test
  void endsEverySignInOfADeactivatedAccountForGood() throws Exception {
    String admin = accessToken(user(Role.ADMIN));
    User target = user(Role.USER);
    String tokens = login(target);
    String access = JsonPath.read(tokens, "$.accessToken");
    MockHttpSession session = webSession(target);

    change(admin, target.getId(), "{\"enabled\":false}").andExpect(status().isOk());
    change(admin, target.getId(), "{\"enabled\":true}").andExpect(status().isOk());

    mvc.perform(
            post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"refreshToken\":\"%s\"}"
                        .formatted(JsonPath.<String>read(tokens, "$.refreshToken"))))
        .andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + access))
        .andExpect(status().isUnauthorized());
    mvc.perform(get("/profile").session(session)).andExpect(redirectedUrl("/login"));
  }

  @Test
  void appliesANewRoleToTokensAlreadyIssued() throws Exception {
    String admin = accessToken(user(Role.ADMIN));
    User other = user(Role.ADMIN);
    String theirs = accessToken(other);

    change(admin, other.getId(), "{\"role\":\"USER\"}").andExpect(status().isOk());

    mvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + theirs))
        .andExpect(status().isForbidden());
  }

  @Test
  void refusesTheAdminsOwnAccount() throws Exception {
    User me = user(Role.ADMIN);

    change(accessToken(me), me.getId(), "{\"role\":\"USER\"}")
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:own-account"));

    assertThat(reload(me).getRole()).isEqualTo(Role.ADMIN);
  }

  @Test
  void answersNotFoundForAnUnknownUser() throws Exception {
    change(accessToken(user(Role.ADMIN)), UUID.randomUUID(), "{\"enabled\":false}")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:user-not-found"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"{}", "{\"role\":\"ROOT\"}", "{\"role\":null,\"enabled\":null}"})
  void checksTheRequest(String body) throws Exception {
    change(accessToken(user(Role.ADMIN)), user(Role.USER).getId(), body)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:validation"));
  }

  @Test
  void isForAdminsOnly() throws Exception {
    User target = user(Role.USER);

    change(accessToken(user(Role.EDITOR)), target.getId(), "{\"enabled\":false}")
        .andExpect(status().isForbidden());

    assertThat(reload(target).isEnabled()).isTrue();
  }

  @Test
  void acceptsOnlyTheSignedInAdminAsActor() {
    User me = user(Role.ADMIN);
    User colleague = user(Role.ADMIN);
    UUID target = user(Role.USER).getId();
    signIn(me);

    assertThatThrownBy(() -> service.change(colleague.getId(), target, Role.EDITOR, null))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(service.change(me.getId(), target, Role.EDITOR, null).role()).isEqualTo(Role.EDITOR);
  }

  @RepeatedTest(10)
  void leavesOneAdminWhenTwoChangeEachOtherAtOnce() throws Exception {
    User one = user(Role.ADMIN);
    User other = user(Role.ADMIN);
    CyclicBarrier start = new CyclicBarrier(2);

    int succeeded = 0;
    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      Future<Boolean> first = executor.submit(() -> demote(start, one, other));
      Future<Boolean> second = executor.submit(() -> demote(start, other, one));
      succeeded = (first.get() ? 1 : 0) + (second.get() ? 1 : 0);
    }

    assertThat(succeeded).isEqualTo(1);
    assertThat(new Role[] {reload(one).getRole(), reload(other).getRole()})
        .containsExactlyInAnyOrder(Role.ADMIN, Role.USER);
  }

  private boolean demote(CyclicBarrier start, User actor, User target) throws Exception {
    signIn(actor);
    start.await();
    try {
      service.change(actor.getId(), target.getId(), Role.USER, null);
      return true;
    } catch (AccessDeniedException e) {
      return false;
    } finally {
      SecurityContextHolder.clearContext();
    }
  }

  private static void signIn(User admin) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken(new Caller(admin.getId()), null, "ROLE_ADMIN"));
  }

  private ResultActions change(String token, UUID id, String body) throws Exception {
    return mvc.perform(
        patch("/api/v1/admin/users/{id}", id)
            .header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  private String login(User user) throws Exception {
    return mvc.perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"login\":\"%s\",\"password\":\"%s\"}"
                        .formatted(user.getUsername(), PASSWORD)))
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  private String accessToken(User user) throws Exception {
    return JsonPath.read(login(user), "$.accessToken");
  }

  private MockHttpSession webSession(User user) throws Exception {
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

  private User reload(User user) {
    return users.findById(user.getId()).orElseThrow();
  }

  private User user(Role role) {
    String name = "adm_" + UUID.randomUUID().toString().substring(0, 8);
    User user = new User(name, name + "@example.com", passwords.encode(PASSWORD));
    user.setRole(role);
    user.setEmailVerified(true);
    return users.save(user);
  }
}
