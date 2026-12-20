package com.mii.blog.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.Role;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminUrlRulesTest extends PostgresTest {

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private AccessTokens tokens;

  @Test
  void refusesUserManagementBeforeLookingAtTheInput() throws Exception {
    String editor = token(Role.EDITOR);

    forbidden(call(get("/api/v1/admin/users?size=1000"), editor));
    forbidden(
        call(
            patch("/api/v1/admin/users/not-an-id")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{"),
            editor));
    forbidden(call(get("/api/v1/admin/users/a/b"), editor));
  }

  @Test
  void keepsTheRestOfTheAdminAreaForEditorsAndAbove() throws Exception {
    forbidden(call(get("/api/v1/admin/later"), token(Role.AUTHOR)));

    // Nothing is there yet: 404 shows that the rule let the request through.
    call(get("/api/v1/admin/later"), token(Role.EDITOR)).andExpect(status().isNotFound());
    call(get("/api/v1/admin/later"), token(Role.ADMIN)).andExpect(status().isNotFound());
  }

  private static void forbidden(ResultActions result) throws Exception {
    result
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:forbidden"));
  }

  private ResultActions call(MockHttpServletRequestBuilder request, String token) throws Exception {
    return mvc.perform(request.header("Authorization", "Bearer " + token));
  }

  private String token(Role role) {
    String name = "url_" + UUID.randomUUID().toString().substring(0, 8);
    User user = new User(name, name + "@example.com", "hash");
    user.setRole(role);
    user.setEmailVerified(true);
    return tokens.issue(users.saveAndFlush(user).getId(), 0);
  }
}
