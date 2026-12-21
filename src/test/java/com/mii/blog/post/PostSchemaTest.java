package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.taxonomy.Category;
import com.mii.blog.taxonomy.CategoryInUseException;
import com.mii.blog.taxonomy.CategoryRepository;
import com.mii.blog.taxonomy.CategoryService;
import com.mii.blog.taxonomy.TagService;
import com.mii.blog.user.Role;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class PostSchemaTest extends PostgresTest {

  @Autowired private PostRepository posts;
  @Autowired private CategoryRepository categories;
  @Autowired private CategoryService categoryService;
  @Autowired private TagService tags;
  @Autowired private UserRepository users;
  @Autowired private UserDetailsService accounts;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private jakarta.persistence.EntityManager entities;

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void keepsACategoryThatHasAPostEvenADeletedOne(boolean deleted) {
    User editor = signInEditor();
    UUID category = categoryService.create(editor.getId(), request()).id();
    Post post = save(editor, categories.findById(category).orElseThrow());
    if (deleted) {
      jdbc.update("update posts set deleted_at = now() where id = ?", post.getId());
    }

    entities.clear();

    assertThatThrownBy(() -> categoryService.delete(editor.getId(), category))
        .isInstanceOf(CategoryInUseException.class);
  }

  @Test
  void storesAPostWithItsTagsAsADraft() {
    User editor = signInEditor();
    UUID category = categoryService.create(editor.getId(), request()).id();

    Post post = save(editor, categories.findById(category).orElseThrow());

    assertThat(post.getStatus()).isEqualTo(PostStatus.DRAFT);
    assertThat(post.getVersion()).isZero();
    assertThat(post.getReadingTimeMinutes()).isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from post_tags where post_id = ?", Integer.class, post.getId()))
        .isEqualTo(1);
  }

  private Post save(User author, Category category) {
    Post post = new Post(author, "p-" + UUID.randomUUID());
    post.write("Title", null, category, tags.findOrCreate(List.of("schema")));
    post.writeContent("text", "<p>text</p>");
    return posts.saveAndFlush(post);
  }

  private static com.mii.blog.taxonomy.CategoryRequest request() {
    return new com.mii.blog.taxonomy.CategoryRequest("In use " + UUID.randomUUID(), null, null);
  }

  private User signInEditor() {
    String name = "schema_" + UUID.randomUUID().toString().substring(0, 8);
    User user = new User(name, name + "@example.com", "hash");
    user.setRole(Role.EDITOR);
    user.setEmailVerified(true);
    users.saveAndFlush(user);
    UserDetails principal = accounts.loadUserByUsername(name);
    SecurityContextHolder.getContext()
        .setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities()));
    return user;
  }
}
