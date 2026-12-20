package com.mii.blog.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Password sign-in, shared by the API and the web form. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class AuthenticationConfig {

  /**
   * The provider also runs a password hash for unknown users, so that they cannot be told apart by
   * time. Account status is checked only after the password, so that it is not revealed to a
   * stranger.
   */
  @Bean
  AuthenticationManager authenticationManager(
      AccountService accounts, PasswordEncoder passwords, LoginAttempts attempts) {
    DaoAuthenticationProvider provider = new DaoAuthenticationProvider(accounts);
    provider.setPasswordEncoder(passwords);
    provider.setPreAuthenticationChecks(user -> {});
    provider.setPostAuthenticationChecks(user -> {
      if (!user.isEnabled()) {
        throw new DisabledException("Account is deactivated");
      }
      if (!((AccountPrincipal) user).isEmailVerified()) {
        throw new EmailNotVerifiedException();
      }
    });
    return new LockingAuthenticationManager(new ProviderManager(provider), accounts, attempts);
  }
}
