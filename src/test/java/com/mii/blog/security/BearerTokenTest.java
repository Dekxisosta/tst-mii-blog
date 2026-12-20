package com.mii.blog.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.Role;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(BearerTokenTest.Probe.class)
class BearerTokenTest extends PostgresTest {

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private AccessTokens tokens;

  @Test
  void identifiesTheCaller() throws Exception {
    User user = user("bearer_ok", Role.USER);

    call("/api/v1/probe/me", tokens.issue(user.getId(), 0))
        .andExpect(status().isOk())
        .andExpect(content().string("bearer_ok"));
  }

  @Test
  void answersAMissingOrForgedTokenWithAProblem() throws Exception {
    mvc.perform(get("/api/v1/probe/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(header().string("WWW-Authenticate", "Bearer"))
        .andExpect(content().contentType("application/problem+json;charset=UTF-8"))
        .andExpect(jsonPath("$.type").value("urn:mii:problem:unauthorized"));
    call("/api/v1/probe/me", "not.a.token")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:unauthorized"));
  }

  @Test
  void appliesRoleChangesToTokensAlreadyIssued() throws Exception {
    User user = user("bearer_role", Role.AUTHOR);
    String token = tokens.issue(user.getId(), 0);

    call("/api/v1/probe/editor", token)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:forbidden"));

    user.setRole(Role.ADMIN);
    users.saveAndFlush(user);
    // ADMIN includes EDITOR through the hierarchy.
    call("/api/v1/probe/editor", token).andExpect(status().isOk());
  }

  @Test
  void stopsATokenOfADeactivatedAccount() throws Exception {
    User user = user("bearer_off", Role.USER);
    String token = tokens.issue(user.getId(), 0);

    user.setEnabled(false);
    users.saveAndFlush(user);

    call("/api/v1/probe/me", token).andExpect(status().isUnauthorized());
  }

  @Test
  void stopsATokenFromBeforeAPasswordChange() throws Exception {
    User user = user("bearer_pw", Role.USER);
    String token = tokens.issue(user.getId(), 0);

    user.changePassword("new-hash");
    users.saveAndFlush(user);

    call("/api/v1/probe/me", token).andExpect(status().isUnauthorized());
    call("/api/v1/probe/me", tokens.issue(user.getId(), 1)).andExpect(status().isOk());
  }

  private ResultActions call(String path, String token) throws Exception {
    return mvc.perform(get(path).header("Authorization", "Bearer " + token));
  }

  private User user(String name, Role role) {
    User user = new User(name, name + "@example.com", "hash");
    user.setEmailVerified(true);
    user.setRole(role);
    return users.saveAndFlush(user);
  }

  @TestConfiguration
  @RestController
  static class Probe {

    @GetMapping("/api/v1/probe/me")
    String me(@AuthenticationPrincipal AccountPrincipal account) {
      return account.getUsername();
    }

    @PreAuthorize("hasRole('EDITOR')")
    @GetMapping("/api/v1/probe/editor")
    String editor() {
      return "ok";
    }
  }
}
