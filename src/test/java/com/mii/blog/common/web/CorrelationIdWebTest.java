package com.mii.blog.common.web;

import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.common.error.ApiExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest
@Import({
  CorrelationIdFilter.class,
  ApiExceptionHandler.class,
  CorrelationIdWebTest.Endpoints.class,
  CorrelationIdWebTest.Security.class
})
class CorrelationIdWebTest {

  @Autowired private MockMvc mvc;

  @Test
  void answersWithTheClientIdOnSuccess() throws Exception {
    mvc.perform(get("/open").header(CorrelationIds.HEADER, "client-id-12345"))
        .andExpect(status().isOk())
        .andExpect(header().string(CorrelationIds.HEADER, "client-id-12345"));
  }

  @Test
  void answersWithTheHeaderOn401() throws Exception {
    mvc.perform(get("/secure"))
        .andExpect(status().isUnauthorized())
        .andExpect(header().exists(CorrelationIds.HEADER));
  }

  @Test
  @WithMockUser(roles = "USER")
  void answersWithTheHeaderOn403() throws Exception {
    mvc.perform(get("/admin"))
        .andExpect(status().isForbidden())
        .andExpect(header().exists(CorrelationIds.HEADER));
  }

  @Test
  void answersWithTheHeaderOn500() throws Exception {
    mvc.perform(get("/crash"))
        .andExpect(status().isInternalServerError())
        .andExpect(header().exists(CorrelationIds.HEADER));
  }

  @Test
  void replacesAnInvalidClientIdInTheHeader() throws Exception {
    mvc.perform(get("/open").header(CorrelationIds.HEADER, "bad id!"))
        .andExpect(status().isOk())
        .andExpect(header().string(CorrelationIds.HEADER, not("bad id!")));
  }

  @Configuration
  @EnableWebSecurity
  static class Security {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
      return http.authorizeHttpRequests(auth ->
              auth.requestMatchers("/open", "/crash")
                  .permitAll()
                  .requestMatchers("/admin")
                  .hasRole("ADMIN")
                  .anyRequest()
                  .authenticated())
          .httpBasic(Customizer.withDefaults())
          .build();
    }
  }

  @RestController
  static class Endpoints {

    @GetMapping("/open")
    String open() {
      return "ok";
    }

    @GetMapping("/secure")
    String secure() {
      return "secret";
    }

    @GetMapping("/admin")
    String admin() {
      return "admin";
    }

    @GetMapping("/crash")
    void crash() {
      throw new IllegalStateException("boom");
    }
  }
}
