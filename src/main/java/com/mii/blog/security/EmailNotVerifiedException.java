package com.mii.blog.security;

import org.springframework.security.authentication.AccountStatusException;

/** Thrown only after the password was found to be correct. */
public class EmailNotVerifiedException extends AccountStatusException {

  public EmailNotVerifiedException() {
    super("Email address is not verified");
  }
}
