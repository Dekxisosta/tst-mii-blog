package com.mii.blog.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Starts with the prod profile; the settings it requires are filled with stand-ins. */
@SpringBootTest(
    properties = {
      "MAIL_HOST=localhost",
      "MAIL_USERNAME=none",
      "MAIL_PASSWORD=none",
      "MAIL_FROM=no-reply@localhost",
      "SITE_BASE_URL=https://blog.example"
    })
@AutoConfigureMockMvc
@ActiveProfiles("prod")
class ApiDocsProdTest extends PostgresTest {

  @Autowired private MockMvc mvc;

  @DynamicPropertySource
  static void signingKey(DynamicPropertyRegistry registry) throws NoSuchAlgorithmException {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    String key =
        Base64.getEncoder().encodeToString(generator.generateKeyPair().getPrivate().getEncoded());
    registry.add("mii.security.jwt.private-key", () -> key);
  }

  @ParameterizedTest
  @ValueSource(strings = {"/v3/api-docs", "/swagger-ui.html", "/swagger-ui/index.html"})
  void servesNoApiDocumentation(String path) throws Exception {
    mvc.perform(get(path)).andExpect(status().isNotFound());
  }
}
