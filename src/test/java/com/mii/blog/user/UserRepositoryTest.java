package com.mii.blog.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mii.blog.support.PostgresTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class UserRepositoryTest extends PostgresTest {

  @Autowired private UserRepository users;

  @Test
  void storesNormalizedIdentifiersAndSafeDefaults() {
    users.saveAndFlush(new User("Ada_L", " Ada@Example.com ", "hash"));

    User found = users.findByUsername("ada_l").orElseThrow();
    assertThat(found.getId()).isNotNull();
    assertThat(found.getCreatedAt()).isNotNull();
    assertThat(found.getEmail()).isEqualTo("ada@example.com");
    assertThat(found.getDisplayName()).isEqualTo("Ada_L");
    assertThat(found.getRole()).isEqualTo(Role.USER);
    assertThat(found.isEnabled()).isTrue();
    assertThat(found.isEmailVerified()).isFalse();
  }

  @Test
  void rejectsAnEmailThatDiffersOnlyInCase() {
    users.saveAndFlush(new User("first", "same@example.com", "hash"));

    assertThatThrownBy(() -> users.saveAndFlush(new User("second", "SAME@example.com", "hash")))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
