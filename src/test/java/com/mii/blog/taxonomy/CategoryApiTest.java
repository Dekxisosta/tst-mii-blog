package com.mii.blog.taxonomy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.admin.AuditAction;
import com.mii.blog.admin.AuditLog;
import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.Role;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CategoryApiTest extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";

  @Autowired private MockMvc mvc;
  @Autowired private CategoryRepository categories;
  @Autowired private UserRepository users;
  @Autowired private PasswordEncoder passwords;
  @Autowired private AuditLog audit;

  @ParameterizedTest
  @EnumSource(Role.class)
  void onlyEditorsAndAboveManageCategories(Role role) throws Exception {
    boolean allowed = role == Role.EDITOR || role == Role.ADMIN;
    String token = token(role);
    Category existing = categories.saveAndFlush(new Category(unique(), unique(), null));
    String name = unique();

    send(post("/api/v1/categories"), token, body(name))
        .andExpect(allowed ? status().isCreated() : status().isForbidden());
    send(put("/api/v1/categories/{id}", existing.getId()), token, body(name + " changed"))
        .andExpect(allowed ? status().isOk() : status().isForbidden());
    send(delete("/api/v1/categories/{id}", existing.getId()), token, "")
        .andExpect(allowed ? status().isNoContent() : status().isForbidden());

    assertThat(categories.existsById(existing.getId())).isEqualTo(!allowed);
  }

  @Test
  void refusesBeforeLookingAtTheInput() throws Exception {
    String author = token(Role.AUTHOR);

    send(post("/api/v1/categories"), author, "{").andExpect(status().isForbidden());
    send(put("/api/v1/categories/not-an-id"), author, "{}").andExpect(status().isForbidden());
    mvc.perform(post("/api/v1/categories").contentType(MediaType.APPLICATION_JSON).content("{"))
        .andExpect(status().isUnauthorized());
    mvc.perform(delete("/api/v1/categories/{id}", UUID.randomUUID()))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void createsUpdatesAndDeletesWithAnAuditTrail() throws Exception {
    String token = token(Role.EDITOR);
    String suffix = unique();

    String created =
        send(
                post("/api/v1/categories"),
                token,
                "{\"name\":\"  News %s \",\"description\":\" \"}".formatted(suffix))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("News " + suffix))
            .andExpect(jsonPath("$.slug").value("news-" + suffix))
            .andExpect(jsonPath("$.description").isEmpty())
            .andReturn()
            .getResponse()
            .getContentAsString();
    UUID id = UUID.fromString(JsonPath.read(created, "$.id"));

    // A change keeps the slug unless one is given, and no change writes no entry.
    String renamed = "{\"name\":\"Other %s\",\"description\":\"Text\"}".formatted(suffix);
    for (int i = 0; i < 2; i++) {
      send(put("/api/v1/categories/{id}", id), token, renamed)
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.slug").value("news-" + suffix))
          .andExpect(jsonPath("$.description").value("Text"));
    }
    send(delete("/api/v1/categories/{id}", id), token, "").andExpect(status().isNoContent());

    assertThat(audit.actionsOn(id))
        .containsExactlyInAnyOrder(
            AuditAction.CATEGORY_CREATED,
            AuditAction.CATEGORY_UPDATED,
            AuditAction.CATEGORY_DELETED);
  }

  @Test
  void answersNotFoundForAnUnknownCategory() throws Exception {
    String token = token(Role.EDITOR);

    send(put("/api/v1/categories/{id}", UUID.randomUUID()), token, body(unique()))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:category-not-found"));
    send(delete("/api/v1/categories/{id}", UUID.randomUUID()), token, "")
        .andExpect(status().isNotFound());
  }

  // Each of these ends in a failed insert, after which this test's transaction is unusable.
  @ParameterizedTest
  @ValueSource(
      strings = {
        "{\"name\":\"UNCATEGORIZED\",\"slug\":\"another-slug\"}",
        "{\"name\":\"Another name\",\"slug\":\"uncategorized\"}"
      })
  void refusesATakenNameOrSlug(String body) throws Exception {
    send(post("/api/v1/categories"), token(Role.EDITOR), body)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:category-exists"));
  }

  @Test
  void refusesARenameToATakenName() throws Exception {
    Category other = categories.saveAndFlush(new Category(unique(), unique(), null));

    send(put("/api/v1/categories/{id}", other.getId()), token(Role.EDITOR), body("uncategorized"))
        .andExpect(status().isConflict());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{}",
        "{\"name\":\"  \"}",
        "{\"name\":\"a\\u0000b\"}",
        "{\"name\":\"ok\",\"slug\":\"Not A Slug\"}",
        "{\"name\":\"ok\",\"slug\":\"\"}",
        "{\"name\":\"ok\",\"description\":\"a\\u0000b\"}"
      })
  void refusesBadInput(String body) throws Exception {
    send(post("/api/v1/categories"), token(Role.EDITOR), body)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:validation"))
        .andExpect(jsonPath("$.errors[0].field").isNotEmpty());
  }

  @Test
  void holdsTheLengthLimits() throws Exception {
    String token = token(Role.EDITOR);
    String body = "{\"name\":\"%s\",\"slug\":\"%s\",\"description\":\"%s\"}";
    String name = "n".repeat(100);
    String slug = "s".repeat(100);
    String description = "d".repeat(500);

    for (String tooLong :
        List.of(
            body.formatted(name + "n", slug, description),
            body.formatted(name, slug + "s", description),
            body.formatted(name, slug, description + "d"))) {
      send(post("/api/v1/categories"), token, tooLong).andExpect(status().isBadRequest());
    }
    send(post("/api/v1/categories"), token, body.formatted(name, slug, description))
        .andExpect(status().isCreated());
  }

  @Test
  void asksForASlugWhenTheNameGivesNone() throws Exception {
    String token = token(Role.EDITOR);

    send(post("/api/v1/categories"), token, "{\"name\":\"日本語\"}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("name"));
    send(post("/api/v1/categories"), token, "{\"name\":\"日本語\",\"slug\":\"nihongo\"}")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.name").value("日本語"));
  }

  @Test
  void refusesMethodsThatTheResourceDoesNotHave() throws Exception {
    String token = token(Role.EDITOR);
    UUID id = UUID.randomUUID();

    send(patch("/api/v1/categories/{id}", id), token, body(unique()))
        .andExpect(status().isMethodNotAllowed());
    send(put("/api/v1/categories"), token, body(unique())).andExpect(status().isMethodNotAllowed());
    send(post("/api/v1/categories/{id}", id), token, body(unique()))
        .andExpect(status().isMethodNotAllowed());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "null",
        "[]",
        "\"text\"",
        "{\"name\":\"ok\",}",
        "{\"name\":\"ok\"",
        "{\"name\":[\"a\"]}",
        "{\"name\":{\"a\":1}}",
        "{\"name\":\"ok\",\"slug\":[]}",
        "{\"name\":\"ok\",\"description\":{}}"
      })
  void refusesMalformedOrWrongTypedBodies(String body) throws Exception {
    String token = token(Role.EDITOR);

    send(post("/api/v1/categories"), token, body).andExpect(status().isBadRequest());
    send(put("/api/v1/categories/{id}", UUID.randomUUID()), token, body)
        .andExpect(status().isBadRequest());
  }

  @Test
  void refusesAnotherMediaTypeThanJson() throws Exception {
    mvc.perform(
            post("/api/v1/categories")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(Role.EDITOR))
                .contentType(MediaType.TEXT_PLAIN)
                .content(body(unique())))
        .andExpect(status().isUnsupportedMediaType());
  }

  @Test
  void refusesIdentifiersThatAreNotUuids() throws Exception {
    String token = token(Role.EDITOR);

    send(delete("/api/v1/categories/{id}", "not-an-id"), token, "")
        .andExpect(status().isBadRequest());
    send(put("/api/v1/categories/{id}", "1"), token, body(unique()))
        .andExpect(status().isBadRequest());
  }

  @Test
  void survivesHostileText() throws Exception {
    String token = token(Role.EDITOR);

    // NEL and NUL are control characters; a zero-width space is not a letter for a slug.
    send(post("/api/v1/categories"), token, "{\"name\":\"a\\u0085b\",\"slug\":\"nel\"}")
        .andExpect(status().isBadRequest());
    send(post("/api/v1/categories"), token, "{\"name\":\"\\u200B\"}")
        .andExpect(status().isBadRequest());
    // A lone surrogate is valid JSON but not valid text: it must never reach a 500.
    int loneSurrogate =
        send(
                post("/api/v1/categories"),
                token,
                "{\"name\":\"lone\\ud800x\",\"slug\":\"lone-surrogate\"}")
            .andReturn()
            .getResponse()
            .getStatus();
    int loneInDescription =
        send(
                post("/api/v1/categories"),
                token,
                "{\"name\":\"lone-desc\",\"slug\":\"lone-desc\",\"description\":\"x\\udc00\"}")
            .andReturn()
            .getResponse()
            .getStatus();
    assertThat(loneSurrogate).isLessThan(500);
    assertThat(loneInDescription).isLessThan(500);
  }

  @Test
  void refusesHugeInputWithoutFailing() throws Exception {
    String token = token(Role.EDITOR);

    send(post("/api/v1/categories"), token, body("n".repeat(1_000_000)))
        .andExpect(status().isBadRequest());
    send(
            post("/api/v1/categories"),
            token,
            "{\"name\":\"huge-desc\",\"slug\":\"huge-desc\",\"description\":\"%s\"}"
                .formatted("d".repeat(2_000_000)))
        .andExpect(status().isBadRequest());
  }

  private ResultActions send(MockHttpServletRequestBuilder request, String token, String body)
      throws Exception {
    return mvc.perform(
        request
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  private static String body(String name) {
    return "{\"name\":\"%s\"}".formatted(name);
  }

  private static String unique() {
    return "c" + UUID.randomUUID().toString().substring(0, 8);
  }

  private String token(Role role) throws Exception {
    String name = "cat_" + UUID.randomUUID().toString().substring(0, 8);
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
    return JsonPath.read(tokens, "$.accessToken");
  }
}
