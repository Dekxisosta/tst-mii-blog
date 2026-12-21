package com.mii.blog.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;

/** Two filter chains: bearer tokens for the API, a session for the web pages. */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

  private static final String[] PUBLIC_POSTS = {
    "/api/v1/auth/register",
    "/api/v1/auth/verify-email",
    "/api/v1/auth/login",
    "/api/v1/auth/refresh",
    "/api/v1/auth/forgot-password",
    "/api/v1/auth/reset-password"
  };

  /**
   * Scripts, styles and htmx come from our own host only, never inline. Frames are refused, and no
   * address is passed on as a referrer because some carry a token.
   */
  private static void securityHeaders(HeadersConfigurer<HttpSecurity> headers) {
    headers
        .contentSecurityPolicy(csp ->
            csp.policyDirectives(
                "default-src 'self'; img-src 'self' data:; object-src 'none';"
                    + " base-uri 'self'; form-action 'self'; frame-ancestors 'none'"))
        .referrerPolicy(r -> r.policy(ReferrerPolicy.NO_REFERRER))
        .httpStrictTransportSecurity(
            hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31536000));
  }

  @Bean
  static RoleHierarchy roleHierarchy() {
    return RoleHierarchyImpl.withDefaultRolePrefix()
        .role("ADMIN")
        .implies("EDITOR")
        .role("EDITOR")
        .implies("AUTHOR")
        .role("AUTHOR")
        .implies("USER")
        .build();
  }

  @Bean
  @Order(1)
  SecurityFilterChain apiChain(
      HttpSecurity http, BearerAccountConverter accounts, SecurityProblems problems)
      throws Exception {
    return http.securityMatcher("/api/**")
        .headers(SecurityConfig::securityHeaders)
        // Safe without CSRF tokens: the API never authenticates from a cookie.
        .csrf(AbstractHttpConfigurer::disable)
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(a ->
            a.requestMatchers(HttpMethod.POST, PUBLIC_POSTS)
                .permitAll()
                // Refused here, before any input is looked at; the services check again.
                .requestMatchers("/api/v1/admin/users/**")
                .hasRole("ADMIN")
                .requestMatchers("/api/v1/admin/**")
                .hasRole("EDITOR")
                // Listed first: "me" would also match the public profile path.
                .requestMatchers("/api/v1/users/me")
                .hasRole("USER")
                .requestMatchers(HttpMethod.GET, "/api/v1/users/*", "/api/v1/categories")
                .permitAll()
                // Anything but the list above. Refused here like the admin area.
                .requestMatchers("/api/v1/categories/**")
                .hasRole("EDITOR")
                // Reading published posts only: one segment, so what lies under a post stays
                // protected.
                .requestMatchers(HttpMethod.GET, "/api/v1/posts", "/api/v1/posts/*", "/api/v1/tags")
                .permitAll()
                .requestMatchers(
                    "/api/v1/posts", "/api/v1/posts/**", "/api/v1/me/posts", "/api/v1/me/posts/**")
                .hasRole("AUTHOR")
                .anyRequest()
                .hasRole("USER"))
        .oauth2ResourceServer(o ->
            o.jwt(jwt -> jwt.jwtAuthenticationConverter(accounts))
                .authenticationEntryPoint(problems)
                .accessDeniedHandler(problems))
        .exceptionHandling(e -> e.authenticationEntryPoint(problems).accessDeniedHandler(problems))
        .build();
  }

  @Bean
  @Order(2)
  SecurityFilterChain webChain(
      HttpSecurity http,
      AccountService accounts,
      AuthenticationManager authentication,
      RateLimiter limiter)
      throws Exception {
    return http.headers(SecurityConfig::securityHeaders)
        // Named explicitly: Spring's default provider would skip the email verification check.
        .authenticationManager(authentication)
        .addFilterAfter(new SessionAccountFilter(accounts), SecurityContextHolderFilter.class)
        .addFilterBefore(
            new LoginRateLimitFilter(limiter), UsernamePasswordAuthenticationFilter.class)
        // Public by default: the blog is for visitors. What needs a sign-in is listed.
        .authorizeHttpRequests(a ->
            a.requestMatchers("/actuator/health", "/actuator/health/**")
                .permitAll()
                .requestMatchers("/actuator", "/actuator/**", "/admin/**")
                .hasRole("ADMIN")
                .requestMatchers("/profile", "/profile/**")
                .authenticated()
                .anyRequest()
                .permitAll())
        .formLogin(form ->
            form.loginPage("/login")
                .usernameParameter("login")
                .passwordParameter("password")
                .failureHandler(SecurityConfig::loginFailed)
                .permitAll())
        .logout(logout -> logout.logoutSuccessUrl("/login?logout"))
        .build();
  }

  /**
   * Disabled and unverified are named only for a correct password, and a lockout happens to unknown
   * logins too, so none of the reasons tells a stranger whether an account exists.
   */
  private static void loginFailed(
      HttpServletRequest request, HttpServletResponse response, AuthenticationException e)
      throws IOException {
    if (e instanceof AccountLockedException locked) {
      response.setHeader(
          HttpHeaders.RETRY_AFTER,
          Long.toString(TooManyRequestsException.seconds(locked.getRetryAfter())));
    }
    String reason =
        switch (e) {
          case AccountLockedException locked -> "=locked";
          case DisabledException disabled -> "=disabled";
          case EmailNotVerifiedException unverified -> "=unverified";
          default -> "";
        };
    response.sendRedirect(request.getContextPath() + "/login?error" + reason);
  }
}
