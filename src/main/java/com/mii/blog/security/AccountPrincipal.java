package com.mii.blog.security;

import com.mii.blog.user.User;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * The signed-in account, the principal of both filter chains. The password hash is erased once
 * authentication has finished.
 */
public final class AccountPrincipal implements UserDetails, CredentialsContainer {

  private final UUID id;
  private final String username;
  private final boolean enabled;
  private final boolean emailVerified;
  // Read together with the password hash, so a sign-in carries the version of what it checked.
  private final int credentialsVersion;
  private final List<GrantedAuthority> authorities;
  private String passwordHash;

  AccountPrincipal(User user) {
    this.id = user.getId();
    this.username = user.getUsername();
    this.enabled = user.isEnabled();
    this.emailVerified = user.isEmailVerified();
    this.credentialsVersion = user.getCredentialsVersion();
    this.authorities = List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
    this.passwordHash = user.getPasswordHash();
  }

  public UUID getId() {
    return id;
  }

  int getCredentialsVersion() {
    return credentialsVersion;
  }

  @Override
  public String getUsername() {
    return username;
  }

  @Override
  public String getPassword() {
    return passwordHash;
  }

  @Override
  public List<GrantedAuthority> getAuthorities() {
    return authorities;
  }

  @Override
  public boolean isEnabled() {
    return enabled;
  }

  public boolean isEmailVerified() {
    return emailVerified;
  }

  @Override
  public void eraseCredentials() {
    passwordHash = null;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof AccountPrincipal principal && id.equals(principal.id);
  }

  @Override
  public int hashCode() {
    return id.hashCode();
  }

  @Override
  public String toString() {
    return "AccountPrincipal[id=" + id + "]";
  }
}
