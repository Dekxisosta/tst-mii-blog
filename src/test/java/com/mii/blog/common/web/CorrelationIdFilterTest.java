package com.mii.blog.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class CorrelationIdFilterTest {

  private final CorrelationIdFilter filter = new CorrelationIdFilter();

  @Test
  void generatesIdWhenNoneIsSent() throws Exception {
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(new MockHttpServletRequest(), response, new MockFilterChain());

    String header = response.getHeader(CorrelationIds.HEADER);
    assertThat(CorrelationIds.isValid(header)).isTrue();
  }

  @Test
  void reusesValidIncomingId() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader(CorrelationIds.HEADER, "client-id-12345");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(request, response, new MockFilterChain());

    assertThat(response.getHeader(CorrelationIds.HEADER)).isEqualTo("client-id-12345");
  }

  @Test
  void replacesInvalidIncomingIdInsteadOfEchoingIt() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader(CorrelationIds.HEADER, "bad\nINFO forged");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(request, response, new MockFilterChain());

    String header = response.getHeader(CorrelationIds.HEADER);
    assertThat(header).doesNotContain("\n").doesNotContain("forged");
    assertThat(CorrelationIds.isValid(header)).isTrue();
  }

  @Test
  void putsIdInMdcDuringTheChainAndRemovesItAfterwards() throws Exception {
    AtomicReference<String> seen = new AtomicReference<>();
    FilterChain chain = (req, res) -> seen.set(MDC.get(CorrelationIds.MDC_KEY));
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(new MockHttpServletRequest(), response, chain);

    assertThat(seen.get()).isEqualTo(response.getHeader(CorrelationIds.HEADER));
    assertThat(MDC.get(CorrelationIds.MDC_KEY)).isNull();
  }

  @Test
  void clearsMdcAndKeepsHeaderWhenTheChainFails() {
    FilterChain failing =
        (req, res) -> {
          throw new ServletException("boom");
        };
    MockHttpServletResponse response = new MockHttpServletResponse();

    assertThatThrownBy(() -> filter.doFilter(new MockHttpServletRequest(), response, failing))
        .isInstanceOf(ServletException.class);

    assertThat(MDC.get(CorrelationIds.MDC_KEY)).isNull();
    assertThat(CorrelationIds.isValid(response.getHeader(CorrelationIds.HEADER))).isTrue();
  }
}
