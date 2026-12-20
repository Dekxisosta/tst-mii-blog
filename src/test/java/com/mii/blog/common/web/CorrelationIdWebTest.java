package com.mii.blog.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.mii.blog.common.error.ApiExceptionHandler;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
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
import org.springframework.test.web.servlet.MvcResult;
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
  void putsTheClientIdInTheMdcOfEveryLogLineOfTheRequest() throws Exception {
    ListAppender<ILoggingEvent> logs = captureLogs();
    try {
      mvc.perform(get("/open").header(CorrelationIds.HEADER, "client-id-67890"))
          .andExpect(status().isOk());

      List<ILoggingEvent> lines =
          logs.list.stream().filter(e -> e.getLoggerName().endsWith("Endpoints")).toList();
      assertThat(lines).hasSize(1);
      assertThat(lines.getFirst().getMDCPropertyMap())
          .containsEntry(CorrelationIds.MDC_KEY, "client-id-67890");
    } finally {
      stopCapture(logs);
    }
  }

  @Test
  void logsTheGeneratedIdWhenTheClientIdIsInvalid() throws Exception {
    ListAppender<ILoggingEvent> logs = captureLogs();
    try {
      MvcResult result =
          mvc.perform(get("/open").header(CorrelationIds.HEADER, "bad id!"))
              .andExpect(status().isOk())
              .andReturn();

      String generated = result.getResponse().getHeader(CorrelationIds.HEADER);
      List<ILoggingEvent> lines =
          logs.list.stream().filter(e -> e.getLoggerName().endsWith("Endpoints")).toList();
      assertThat(lines).hasSize(1);
      assertThat(lines.getFirst().getMDCPropertyMap())
          .containsEntry(CorrelationIds.MDC_KEY, generated)
          .satisfies(mdc -> assertThat(mdc.get(CorrelationIds.MDC_KEY)).isNotEqualTo("bad id!"));
    } finally {
      stopCapture(logs);
    }
  }

  @Test
  void removesTheIdFromTheMdcAfterTheRequest() throws Exception {
    mvc.perform(get("/open").header(CorrelationIds.HEADER, "client-id-13579"))
        .andExpect(status().isOk());

    assertThat(MDC.get(CorrelationIds.MDC_KEY)).isNull();
  }

  private static ListAppender<ILoggingEvent> captureLogs() {
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    rootLogger().addAppender(appender);
    return appender;
  }

  private static void stopCapture(ListAppender<ILoggingEvent> appender) {
    rootLogger().detachAppender(appender);
    appender.stop();
  }

  private static ch.qos.logback.classic.Logger rootLogger() {
    return (ch.qos.logback.classic.Logger)
        LoggerFactory.getLogger(ch.qos.logback.classic.Logger.ROOT_LOGGER_NAME);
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

    private static final Logger log = LoggerFactory.getLogger(Endpoints.class);

    @GetMapping("/open")
    String open() {
      log.info("handling open request");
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
