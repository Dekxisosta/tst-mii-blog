package com.mii.blog.taxonomy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.Role;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;

/** The role rules of the service itself, and two writes at the same moment. Not transactional. */
@SpringBootTest
class CategoryServiceTest extends PostgresTest {

  @Autowired private CategoryService service;
  @Autowired private UserRepository users;
  @Autowired private UserDetailsService accounts;

  @AfterEach
  void signOut() {
    SecurityContextHolder.clearContext();
  }

  @ParameterizedTest
  @EnumSource(
      value = Role.class,
      names = {"USER", "AUTHOR"})
  void refusesWritesBelowEditor(Role role) {
    User user = user(role);
    signIn(user);
    CategoryRequest request = new CategoryRequest("Refused " + user.getUsername(), null, null);
    UUID id = UUID.randomUUID();

    assertThatThrownBy(() -> service.create(user.getId(), request))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> service.update(user.getId(), id, request))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> service.delete(user.getId(), id))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void refusesToActInSomeoneElsesName() {
    signIn(user(Role.EDITOR));

    assertThatThrownBy(() -> service.delete(UUID.randomUUID(), UUID.randomUUID()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void createsOneCategoryWhenTwoRequestsRace() throws Exception {
    User editor = user(Role.EDITOR);
    CategoryRequest request = new CategoryRequest("Race " + editor.getUsername(), null, null);
    CountDownLatch start = new CountDownLatch(1);

    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      List<Future<CategoryResponse>> results =
          List.of(
              pool.submit(() -> createAfter(start, editor, request)),
              pool.submit(() -> createAfter(start, editor, request)));
      start.countDown();

      List<UUID> created = new ArrayList<>();
      List<Throwable> refused = new ArrayList<>();
      for (Future<CategoryResponse> result : results) {
        try {
          created.add(result.get().id());
        } catch (ExecutionException e) {
          refused.add(e.getCause());
        }
      }
      // Removed again, because all tests share one database.
      signIn(editor);
      created.forEach(id -> service.delete(editor.getId(), id));

      assertThat(created).hasSize(1);
      assertThat(refused).singleElement().isInstanceOf(CategoryExistsException.class);
    }
  }

  private CategoryResponse createAfter(CountDownLatch start, User editor, CategoryRequest request)
      throws InterruptedException {
    signIn(editor);
    start.await();
    try {
      return service.create(editor.getId(), request);
    } finally {
      SecurityContextHolder.clearContext();
    }
  }

  private void signIn(User user) {
    UserDetails principal = accounts.loadUserByUsername(user.getUsername());
    SecurityContextHolder.getContext()
        .setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities()));
  }

  private User user(Role role) {
    String name = "svc_" + UUID.randomUUID().toString().substring(0, 8);
    User user = new User(name, name + "@example.com", "hash");
    user.setRole(role);
    user.setEmailVerified(true);
    return users.saveAndFlush(user);
  }
}
