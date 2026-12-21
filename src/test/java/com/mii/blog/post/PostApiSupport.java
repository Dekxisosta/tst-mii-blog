package com.mii.blog.post;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.Role;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

/**
 * Signs authors in and sends them requests. Not transactional, so that every request commits as it
 * does in production; the data of each test is its own.
 */
@SpringBootTest
@AutoConfigureMockMvc
abstract class PostApiSupport extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";

  @Autowired protected MockMvc mvc;
  @Autowired protected UserRepository users;
  @Autowired protected PasswordEncoder passwords;
  @Autowired protected JsonMapper json;
  @Autowired protected JdbcTemplate jdbc;

  protected record Account(UUID id, String username, String token) {}

  protected Account account(Role role) throws Exception {
    String name = "post_" + unique();
    User user = new User(name, name + "@example.com", passwords.encode(PASSWORD));
    user.setRole(role);
    user.setEmailVerified(true);
    users.saveAndFlush(user);
    String tokens =
        mvc.perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"login\":\"%s\",\"password\":\"%s\"}".formatted(name, PASSWORD)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return new Account(user.getId(), name, JsonPath.read(tokens, "$.accessToken"));
  }

  protected UUID uncategorized() {
    return jdbc.queryForObject(
        "select id from categories where slug = 'uncategorized'", UUID.class);
  }

  /** A valid request with a title of its own; change it before sending. */
  protected Map<String, Object> draft() {
    Map<String, Object> body = new HashMap<>();
    body.put("title", "Title " + unique());
    body.put("contentMd", "Some *text*.");
    body.put("categoryId", uncategorized());
    return body;
  }

  protected ResultActions send(MockHttpServletRequestBuilder request, Account account, Object body)
      throws Exception {
    return mvc.perform(
        request
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + account.token())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body instanceof String text ? text : json.writeValueAsString(body)));
  }

  /** Creates the post and returns the response body. */
  protected String create(Account author, Map<String, Object> body) throws Exception {
    return send(post("/api/v1/posts"), author, body)
        .andExpect(status().isCreated())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  protected static String unique() {
    return "u" + UUID.randomUUID().toString().substring(0, 8);
  }
}
