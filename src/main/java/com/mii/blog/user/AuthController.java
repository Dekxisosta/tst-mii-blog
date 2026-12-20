package com.mii.blog.user;

import com.mii.blog.security.RateLimit;
import com.mii.blog.security.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

  private final RegistrationService registration;
  private final UserMapper mapper;

  private final PasswordResetService passwordReset;
  private final RateLimiter limiter;

  AuthController(
      RegistrationService registration,
      PasswordResetService passwordReset,
      UserMapper mapper,
      RateLimiter limiter) {
    this.registration = registration;
    this.passwordReset = passwordReset;
    this.mapper = mapper;
    this.limiter = limiter;
  }

  @PostMapping("/forgot-password")
  @ResponseStatus(HttpStatus.ACCEPTED)
  void forgotPassword(
      @Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest client) {
    limiter.check(RateLimit.FORGOT_PASSWORD, client);
    passwordReset.requestReset(request.email());
  }

  @PostMapping("/reset-password")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void resetPassword(@Valid @RequestBody ResetPasswordRequest request, HttpServletRequest client) {
    limiter.check(RateLimit.RESET_PASSWORD, client);
    passwordReset.reset(request.token(), request.password());
  }

  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  Profile register(@Valid @RequestBody RegisterRequest request, HttpServletRequest client) {
    limiter.check(RateLimit.REGISTER, client);
    return mapper.toProfile(registration.register(request));
  }

  @PostMapping("/verify-email")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
    registration.verifyEmail(request.token());
  }
}
