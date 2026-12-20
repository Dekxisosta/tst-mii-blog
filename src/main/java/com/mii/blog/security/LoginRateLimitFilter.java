package com.mii.blog.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/** Limits the web login form, which Spring Security handles before any controller. */
class LoginRateLimitFilter extends OncePerRequestFilter {

  private final RequestMatcher login =
      PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/login");
  private final RateLimiter limiter;

  LoginRateLimitFilter(RateLimiter limiter) {
    this.limiter = limiter;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    if (login.matches(request)) {
      try {
        limiter.check(RateLimit.LOGIN, request);
      } catch (TooManyRequestsException e) {
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(e.getRetryAfterSeconds()));
        response.sendRedirect(request.getContextPath() + "/login?error=limited");
        return;
      }
    }
    chain.doFilter(request, response);
  }
}
