package com.mii.blog.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.support.PostgresTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
class AdminUserListTest extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private PasswordEncoder passwords;
  @Autowired private UserAdminService service;

  @Test
  void returnsAPageWithoutSecrets() throws Exception {
    String token = token(Role.ADMIN);

    list(token, "?size=1&sort=createdAt,desc")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()").value(1))
        .andExpect(jsonPath("$.content[0].username").isNotEmpty())
        .andExpect(jsonPath("$.content[0].enabled").value(true))
        .andExpect(jsonPath("$.content[0].passwordHash").doesNotExist())
        .andExpect(jsonPath("$.content[0].credentialsVersion").doesNotExist())
        .andExpect(jsonPath("$.page").value(0))
        .andExpect(jsonPath("$.size").value(1))
        .andExpect(jsonPath("$.totalElements").isNumber())
        .andExpect(jsonPath("$.totalPages").isNumber());
    list(token, "").andExpect(jsonPath("$.size").value(20));
  }

  @ParameterizedTest
  @CsvSource({
    "size=101, size",
    "size=0, size",
    "size=ten, size",
    "page=-1, page",
    "sort=passwordHash, sort",
    "'sort=username,sideways', sort"
  })
  void refusesWhatIsNotAllowed(String query, String field) throws Exception {
    list(token(Role.ADMIN), "?" + query)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:validation"))
        .andExpect(jsonPath("$.errors[0].field").value(field));
  }

  @Test
  void isForAdminsOnly() throws Exception {
    list(token(Role.EDITOR), "")
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:forbidden"));
    mvc.perform(get("/api/v1/admin/users")).andExpect(status().isUnauthorized());
  }

  @Test
  @WithMockUser(roles = "EDITOR")
  void refusesOthersAtTheServiceToo() {
    assertThatThrownBy(() -> service.list(0, 20, null)).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(roles = "ADMIN")
  void checksItsArgumentsItself() {
    assertThat(service.list(0, 100, "role,desc").size()).isEqualTo(100);
    assertThatThrownBy(() -> service.list(0, 101, null)).isInstanceOf(InvalidPageException.class);
    assertThatThrownBy(() -> service.list(0, 20, "passwordHash"))
        .isInstanceOf(InvalidPageException.class);
  }

  private ResultActions list(String token, String query) throws Exception {
    return mvc.perform(
        get("/api/v1/admin/users" + query).header("Authorization", "Bearer " + token));
  }

  private String token(Role role) throws Exception {
    String name = "list_" + UUID.randomUUID().toString().substring(0, 8);
    User user = new User(name, name + "@example.com", passwords.encode(PASSWORD));
    user.setRole(role);
    user.setEmailVerified(true);
    users.save(user);
    String body =
        mvc.perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"login\":\"%s\",\"password\":\"%s\"}".formatted(name, PASSWORD)))
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$.accessToken");
  }
}
