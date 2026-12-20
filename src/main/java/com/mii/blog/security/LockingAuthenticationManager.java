package com.mii.blog.security;

import com.mii.blog.user.User;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.Authentication;

/** Applies the lockout around the password check, for the API and the web form alike. */
class LockingAuthenticationManager implements AuthenticationManager {

  private final AuthenticationManager passwordCheck;
  private final AccountService accounts;
  private final LoginAttempts attempts;

  LockingAuthenticationManager(
      AuthenticationManager passwordCheck, AccountService accounts, LoginAttempts attempts) {
    this.passwordCheck = passwordCheck;
    this.accounts = accounts;
    this.attempts = attempts;
  }

  @Override
  public Authentication authenticate(Authentication request) {
    String login = request.getName();
    String key = LoginAttempts.key(accounts.findId(login), User.normalize(login));
    attempts.count(key);
    try {
      Authentication result = passwordCheck.authenticate(request);
      attempts.clear(key);
      return result;
    } catch (DisabledException | EmailNotVerifiedException e) {
      // Thrown only for the right password, so it was no failed attempt.
      attempts.clear(key);
      throw e;
    }
  }
}
