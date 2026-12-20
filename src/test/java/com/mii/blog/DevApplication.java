package com.mii.blog;

import com.mii.blog.support.PostgresDatabase;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/**
 * Runs the app without Docker: temporary PostgreSQL, and emails written to target/dev-mail. Started
 * by scripts/dev.sh.
 */
public class DevApplication {

  public static void main(String[] args) {
    // Stopping Maven does not stop this process on Windows, so follow it. The exit hooks then stop
    // the database as well.
    ProcessHandle.current()
        .parent()
        .ifPresent(maven -> maven.onExit().thenRun(() -> System.exit(0)));
    PostgresDatabase database = PostgresDatabase.shared();
    SpringApplication application =
        new SpringApplication(MiiBlogApplication.class, DevMailConfiguration.class);
    application.setAdditionalProfiles("local");
    application.setDefaultProperties(Map.of("management.health.mail.enabled", "false"));
    System.setProperty("spring.datasource.url", database.url());
    System.setProperty("spring.datasource.username", database.username());
    System.setProperty("spring.datasource.password", database.password());
    application.run(args);
  }

  @TestConfiguration
  static class DevMailConfiguration {

    @Bean
    @Primary
    JavaMailSender fileMailSender() {
      return new JavaMailSenderImpl() {
        @Override
        protected void doSend(MimeMessage[] messages, Object[] originals) {
          try {
            Path folder = Files.createDirectories(Path.of("target", "dev-mail"));
            for (MimeMessage message : messages) {
              Path file = folder.resolve(System.currentTimeMillis() + ".eml");
              try (OutputStream out = Files.newOutputStream(file)) {
                message.writeTo(out);
              }
            }
          } catch (IOException | jakarta.mail.MessagingException e) {
            throw new MailSendException("Cannot write the email to target/dev-mail", e);
          }
        }
      };
    }
  }
}
