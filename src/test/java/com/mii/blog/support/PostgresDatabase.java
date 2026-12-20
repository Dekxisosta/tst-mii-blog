package com.mii.blog.support;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * One real PostgreSQL per JVM: a Testcontainers container when Docker is available (CI), otherwise
 * an embedded server.
 */
public record PostgresDatabase(String url, String username, String password) {

  private static final class Holder {
    static final PostgresDatabase INSTANCE = start();
  }

  public static PostgresDatabase shared() {
    return Holder.INSTANCE;
  }

  private static PostgresDatabase start() {
    if (DockerClientFactory.instance().isDockerAvailable()) {
      PostgreSQLContainer container = new PostgreSQLContainer("postgres:17-alpine");
      container.start();
      return new PostgresDatabase(
          container.getJdbcUrl(), container.getUsername(), container.getPassword());
    }
    try {
      EmbeddedPostgres postgres = EmbeddedPostgres.builder().start();
      return new PostgresDatabase(
          postgres.getJdbcUrl("postgres", "postgres"), "postgres", "postgres");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
