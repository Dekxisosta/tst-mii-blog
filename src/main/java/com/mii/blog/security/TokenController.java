package com.mii.blog.security;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
class TokenController {

  private final AuthenticationManager authentication;
  private final TokenService tokens;

  private final RateLimiter limiter;

  TokenController(AuthenticationManager authentication, TokenService tokens, RateLimiter limiter) {
    this.limiter = limiter;
    this.authentication = authentication;
    this.tokens = tokens;
  }

  @PostMapping("/refresh")
  Tokens refresh(@Valid @RequestBody RefreshRequest request) {
    return tokens.refresh(request.refreshToken());
  }

  @SecurityRequirement(name = ApiDocsConfig.BEARER)
  @PostMapping("/logout")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void logout(
      @AuthenticationPrincipal AccountPrincipal account,
      @Valid @RequestBody RefreshRequest request) {
    tokens.signOut(account.getId(), request.refreshToken());
  }

  @PostMapping("/login")
  Tokens login(@Valid @RequestBody LoginRequest request, HttpServletRequest client) {
    limiter.check(RateLimit.LOGIN, client);
    try {
      AccountPrincipal account =
          (AccountPrincipal)
              authentication
                  .authenticate(
                      UsernamePasswordAuthenticationToken.unauthenticated(
                          request.login(), request.password()))
                  .getPrincipal();
      return tokens.signIn(account.getId(), account.getCredentialsVersion());
    } catch (AccountLockedException e) {
      throw TooManyRequestsException.accountLocked(e.getRetryAfter());
    } catch (BadCredentialsException e) {
      throw LoginException.invalidCredentials();
    } catch (DisabledException e) {
      throw LoginException.accountDisabled();
    } catch (EmailNotVerifiedException e) {
      throw LoginException.emailNotVerified();
    }
  }
}
