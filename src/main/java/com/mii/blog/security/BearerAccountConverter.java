package com.mii.blog.security;

import java.util.UUID;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

/**
 * Reads the account behind an access token from the database, so that a role change or a
 * deactivation works at once.
 */
@Component
class BearerAccountConverter implements Converter<Jwt, AbstractAuthenticationToken> {

  private final AccountService accounts;

  BearerAccountConverter(AccountService accounts) {
    this.accounts = accounts;
  }

  @Override
  public AbstractAuthenticationToken convert(Jwt jwt) {
    AccountPrincipal account =
        accounts
            .findActive(UUID.fromString(jwt.getSubject()))
            .orElseThrow(() -> new InvalidBearerTokenException("Account is not active"));
    return UsernamePasswordAuthenticationToken.authenticated(
        account, null, account.getAuthorities());
  }
}
