package com.mii.blog.support;

import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Base class for every test that needs a database. */
@ActiveProfiles("test")
public abstract class PostgresTest {

  @DynamicPropertySource
  static void datasource(DynamicPropertyRegistry registry) {
    PostgresDatabase database = PostgresDatabase.shared();
    registry.add("spring.datasource.url", database::url);
    registry.add("spring.datasource.username", database::username);
    registry.add("spring.datasource.password", database::password);
  }
}
