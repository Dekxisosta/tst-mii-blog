package com.mii.blog.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ApiLoginTest extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private PasswordEncoder passwords;
  @Autowired private RefreshTokenRepository refreshTokens;
  @Autowired private JwtDecoder decoder;

  @Test
  void issuesBothTokensAndStoresOnlyTheHash() throws Exception {
    User user = user("api_login", true, true);

    String body =
        login("api_login", PASSWORD)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.expiresIn").value(900))
            .andReturn()
            .getResponse()
            .getContentAsString();

    String accessToken = JsonPath.read(body, "$.accessToken");
    String refreshToken = JsonPath.read(body, "$.refreshToken");
    assertThat(decoder.decode(accessToken).getSubject()).isEqualTo(user.getId().toString());
    assertThat(refreshTokens.findByUserId(user.getId()))
        .singleElement()
        .satisfies(stored -> {
          assertThat(stored.getTokenHash()).isEqualTo(OpaqueTokens.hash(refreshToken));
          assertThat(stored.getExpiresAt())
              .isCloseTo(
                  Instant.now().plus(Duration.ofDays(7)),
                  org.assertj.core.api.Assertions.within(1, ChronoUnit.MINUTES));
        });
  }

  @ParameterizedTest
  @CsvSource({
    "api_ok, wrong horse battery, 401, invalid-credentials",
    "api_nobody, correct horse battery, 401, invalid-credentials",
    "api_off, correct horse battery, 403, account-disabled",
    "api_new, correct horse battery, 403, email-not-verified"
  })
  void refusesWithAProblem(String login, String password, int code, String slug) throws Exception {
    user("api_ok", true, true);
    user("api_off", true, false);
    user("api_new", false, true);

    login(login, password)
        .andExpect(status().is(code))
        .andExpect(jsonPath("$.type").value("urn:mii:problem:" + slug));
  }

  @Test
  void validatesTheRequest() throws Exception {
    login("", PASSWORD)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("login"));
  }

  private ResultActions login(String login, String password) throws Exception {
    String body =
        """
        {"login":"%s","password":"%s"}\
        """
            .formatted(login, password);
    return mvc.perform(
        post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body));
  }

  private User user(String name, boolean verified, boolean enabled) {
    User user = new User(name, name + "@example.com", passwords.encode(PASSWORD));
    user.setEmailVerified(verified);
    user.setEnabled(enabled);
    return users.saveAndFlush(user);
  }
}
