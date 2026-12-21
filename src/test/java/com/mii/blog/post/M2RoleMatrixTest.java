package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.user.Role;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * The role matrix of M2 (spec section 7.2, contracts.md "M2: content"): every content endpoint
 * against a visitor, a USER, a demoted author, an author on their own post and on another's (a
 * draft and a public post), an editor and an admin. A refused request changes nothing.
 */
class M2RoleMatrixTest extends PostLifecycleSupport {

  /** Who asks. */
  enum Caller {
    ANONYMOUS,
    USER,
    DEMOTED_AUTHOR,
    OWNER,
    OTHER_AUTHOR_ON_DRAFT,
    OTHER_AUTHOR_ON_PUBLIC,
    EDITOR,
    ADMIN
  }

  /** The endpoints that act on one post, as the owner or an editor. */
  enum OnePost {
    OWN_POST,
    REVISIONS,
    UPDATE,
    CHANGE_STATUS,
    DELETE,
    RESTORE
  }

  /** 401 for a visitor, 403 for a signed-in caller who may not, else the success code. */
  private static int expected(OnePost endpoint, Caller caller) {
    return switch (caller) {
      case ANONYMOUS -> 401;
      case USER, DEMOTED_AUTHOR -> 403;
      case OWNER, EDITOR, ADMIN -> endpoint == OnePost.DELETE ? 204 : 200;
      case OTHER_AUTHOR_ON_DRAFT -> 404;
      // A public post says 403. A deleted post is not public, so restoring one says 404.
      case OTHER_AUTHOR_ON_PUBLIC -> endpoint == OnePost.RESTORE ? 404 : 403;
    };
  }

  @ParameterizedTest
  @EnumSource(OnePost.class)
  void onePostActionsAreForTheOwnerAndEditorsOnly(OnePost endpoint) throws Exception {
    Account author = account(Role.AUTHOR);
    Account demoted = account(Role.AUTHOR);
    Account other = account(Role.AUTHOR);
    Map<Caller, Account> who = new EnumMap<>(Caller.class);
    who.put(Caller.OWNER, author);
    who.put(Caller.DEMOTED_AUTHOR, demoted);
    who.put(Caller.OTHER_AUTHOR_ON_DRAFT, other);
    who.put(Caller.OTHER_AUTHOR_ON_PUBLIC, other);
    who.put(Caller.USER, account(Role.USER));
    who.put(Caller.EDITOR, account(Role.EDITOR));
    who.put(Caller.ADMIN, account(Role.ADMIN));

    // Each caller gets a post of its own, because a permitted call changes it.
    Map<Caller, UUID> targets = new EnumMap<>(Caller.class);
    for (Caller caller : Caller.values()) {
      UUID id = newDraft(caller == Caller.DEMOTED_AUTHOR ? demoted : author);
      if (endpoint == OnePost.RESTORE) {
        jdbc.update("update posts set deleted_at = now() where id = ?", id);
      } else if (caller == Caller.OTHER_AUTHOR_ON_PUBLIC) {
        jdbc.update("update posts set status = 'PUBLISHED', published_at = now() where id = ?", id);
      }
      targets.put(caller, id);
    }
    // Demoted only after its post exists: the author role is needed to create it.
    jdbc.update("update users set role = 'USER' where id = ?", demoted.id());

    for (Caller caller : Caller.values()) {
      UUID id = targets.get(caller);
      int want = expected(endpoint, caller);
      String before = stateOf(id);

      call(endpoint, who.get(caller), id).andExpect(status().is(want));

      if (want >= 300) {
        assertThat(stateOf(id)).as("%s by %s", endpoint, caller).isEqualTo(before);
      }
    }
  }

  @ParameterizedTest
  @EnumSource(Caller.class)
  void createPostIsForAuthorsAndAbove(Caller caller) throws Exception {
    Account account = signedIn(caller);
    int want =
        switch (caller) {
          case ANONYMOUS -> 401;
          case USER, DEMOTED_AUTHOR -> 403;
          default -> 201;
        };

    ResultActions result =
        account == null
            ? mvc.perform(
                post("/api/v1/posts")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(draft())))
            : send(post("/api/v1/posts"), account, draft());
    result.andExpect(status().is(want));

    if (want == 201) {
      String body = result.andReturn().getResponse().getContentAsString();
      assertThat(JsonPath.<String>read(body, "$.status")).isEqualTo("DRAFT");
    }
  }

  @ParameterizedTest
  @EnumSource(Caller.class)
  void ownPostsAreListedForAuthorsAndAboveOnly(Caller caller) throws Exception {
    Account author = account(Role.AUTHOR);
    UUID mine = newDraft(author);
    Account account = caller == Caller.OWNER ? author : signedIn(caller);
    boolean authorOrAbove =
        caller != Caller.ANONYMOUS && caller != Caller.USER && caller != Caller.DEMOTED_AUTHOR;
    int want = account == null ? 401 : authorOrAbove ? 200 : 403;

    ResultActions result =
        account == null
            ? mvc.perform(get("/api/v1/me/posts"))
            : send(get("/api/v1/me/posts"), account, "");
    result.andExpect(status().is(want));
    // Each author sees their own posts only; the owner's draft is in the owner's list alone.
    if (want == 200 && caller == Caller.OWNER) {
      result.andExpect(jsonPath("$.content[*].id", hasItem(mine.toString())));
    }
    if (want == 200 && caller == Caller.OTHER_AUTHOR_ON_DRAFT) {
      result.andExpect(jsonPath("$.content[*].id", not(hasItem(mine.toString()))));
    }
  }

  @ParameterizedTest
  @EnumSource(Caller.class)
  void publicReadsAreTheSameForEveryCaller(Caller caller) throws Exception {
    Account author = account(Role.AUTHOR);
    UUID draftId = newDraft(author);
    String draftSlug = slugOf(draftId);
    UUID publicId = newDraft(author);
    jdbc.update(
        "update posts set status = 'PUBLISHED', published_at = now() where id = ?", publicId);
    String publicSlug = slugOf(publicId);
    Account account = signedIn(caller);

    read("/api/v1/posts", account).andExpect(status().isOk());
    read("/api/v1/posts/" + publicSlug, account)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.slug").value(publicSlug));
    // Not public for anyone, its owner included.
    read("/api/v1/posts/" + draftSlug, account).andExpect(status().isNotFound());
    read("/api/v1/tags", account).andExpect(status().isOk());
    read("/api/v1/categories", account).andExpect(status().isOk());
  }

  @ParameterizedTest
  @EnumSource(Caller.class)
  void categoriesAreForEditorsAndAboveOnly(Caller caller) throws Exception {
    Account editor = account(Role.EDITOR);
    String edited = categoryId(editor, "Edit " + unique());
    String removed = categoryId(editor, "Remove " + unique());
    Account account = signedIn(caller);
    boolean editorOrAbove = caller == Caller.EDITOR || caller == Caller.ADMIN;

    category(account, "POST", "/api/v1/categories", editorOrAbove, 201);
    category(account, "PUT", "/api/v1/categories/" + edited, editorOrAbove, 200);
    category(account, "DELETE", "/api/v1/categories/" + removed, editorOrAbove, 204);
  }

  /** Sends one category request; a visitor gets 401, anyone else not an editor gets 403. */
  private void category(Account account, String method, String path, boolean allowed, int success)
      throws Exception {
    MockHttpServletRequestBuilder request =
        switch (method) {
          case "POST" -> post(path);
          case "PUT" -> put(path);
          default -> delete(path);
        };
    Map<String, Object> body = Map.of("name", "Matrix " + unique(), "description", "Text");
    ResultActions result =
        account == null
            ? mvc.perform(
                request
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(body)))
            : send(request, account, method.equals("DELETE") ? "" : body);
    int want = account == null ? 401 : allowed ? success : 403;
    result.andExpect(status().is(want));
  }

  /** A category made by an editor, for the category tests. */
  private String categoryId(Account editor, String name) throws Exception {
    String body =
        send(post("/api/v1/categories"), editor, Map.of("name", name, "description", "Text"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$.id");
  }

  private String slugOf(UUID id) {
    return jdbc.queryForObject("select slug from posts where id = ?", String.class, id);
  }

  private ResultActions read(String path, Account account) throws Exception {
    return account == null ? mvc.perform(get(path)) : send(get(path), account, "");
  }

  /** The account a caller signs in with; a demoted author is made a USER after its post exists. */
  private Account signedIn(Caller caller) throws Exception {
    return switch (caller) {
      case ANONYMOUS -> null;
      case USER -> account(Role.USER);
      case DEMOTED_AUTHOR -> {
        Account demoted = account(Role.AUTHOR);
        jdbc.update("update users set role = 'USER' where id = ?", demoted.id());
        yield demoted;
      }
      case OWNER, OTHER_AUTHOR_ON_DRAFT, OTHER_AUTHOR_ON_PUBLIC -> account(Role.AUTHOR);
      case EDITOR -> account(Role.EDITOR);
      case ADMIN -> account(Role.ADMIN);
    };
  }

  private ResultActions call(OnePost endpoint, Account account, UUID id) throws Exception {
    MockHttpServletRequestBuilder request =
        switch (endpoint) {
          case OWN_POST -> get("/api/v1/me/posts/{id}", id);
          case REVISIONS -> get("/api/v1/posts/{id}/revisions", id);
          case UPDATE -> put("/api/v1/posts/{id}", id);
          case CHANGE_STATUS -> patch("/api/v1/posts/{id}/status", id);
          case DELETE -> delete("/api/v1/posts/{id}", id);
          case RESTORE -> post("/api/v1/posts/{id}/restore", id);
        };
    String body =
        switch (endpoint) {
          case UPDATE -> {
            Map<String, Object> update = draft();
            update.put("version", version(id));
            yield json.writeValueAsString(update);
          }
          case CHANGE_STATUS ->
              json.writeValueAsString(Map.of("status", "PUBLISHED", "version", version(id)));
          default -> "";
        };
    if (account == null) {
      return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }
    return send(request, account, body);
  }

  /** The status, deletion and version of a post, to show that a refused request changed nothing. */
  private String stateOf(UUID id) {
    return jdbc.queryForObject(
        "select status || ' ' || (deleted_at is not null) || ' ' || version from posts where id = ?",
        String.class,
        id);
  }
}
