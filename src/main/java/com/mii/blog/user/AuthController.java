package com.mii.blog.user;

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

  AuthController(RegistrationService registration, UserMapper mapper) {
    this.registration = registration;
    this.mapper = mapper;
  }

  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  Profile register(@Valid @RequestBody RegisterRequest request) {
    return mapper.toProfile(registration.register(request));
  }

  @PostMapping("/verify-email")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
    registration.verifyEmail(request.token());
  }
}
