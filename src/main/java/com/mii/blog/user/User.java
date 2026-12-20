package com.mii.blog.user;

import com.mii.blog.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.Locale;
import org.hibernate.annotations.DynamicUpdate;

@Entity
@Table(name = "users")
// An update writes only what changed, so it cannot put back an old password or version.
@DynamicUpdate
public class User extends BaseEntity {

  @Column(nullable = false, length = 30)
  private String username;

  @Column(nullable = false, length = 254)
  private String email;

  @Column(nullable = false)
  private String passwordHash;

  @Column(nullable = false)
  private int credentialsVersion;

  @Column(nullable = false, length = 80)
  private String displayName;

  @Column(length = 500)
  private String bio;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private Role role = Role.USER;

  @Column(nullable = false)
  private boolean enabled = true;

  @Column(nullable = false)
  private boolean emailVerified;

  protected User() {}

  /** Creates an unverified reader. The display name starts as the username. */
  public User(String username, String email, String passwordHash) {
    this.username = normalize(username);
    this.email = normalize(email);
    this.passwordHash = passwordHash;
    this.displayName = username.strip();
  }

  /** The form in which usernames and emails are stored and looked up. */
  public static String normalize(String identifier) {
    return identifier.strip().toLowerCase(Locale.ROOT);
  }

  public String getUsername() {
    return username;
  }

  public String getEmail() {
    return email;
  }

  public String getPasswordHash() {
    return passwordHash;
  }

  /** Sign-ins and access tokens made with an earlier version stop working. */
  public int getCredentialsVersion() {
    return credentialsVersion;
  }

  public void changePassword(String passwordHash) {
    this.passwordHash = passwordHash;
    this.credentialsVersion++;
  }

  /** Ends every web session and access token made so far, for good. */
  public void endSignIns() {
    this.credentialsVersion++;
  }

  public String getDisplayName() {
    return displayName;
  }

  public void setDisplayName(String displayName) {
    this.displayName = displayName;
  }

  public String getBio() {
    return bio;
  }

  public void setBio(String bio) {
    this.bio = bio;
  }

  public Role getRole() {
    return role;
  }

  public void setRole(Role role) {
    this.role = role;
  }

  public boolean isEnabled() {
    return enabled;
  }

  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  public boolean isEmailVerified() {
    return emailVerified;
  }

  public void setEmailVerified(boolean emailVerified) {
    this.emailVerified = emailVerified;
  }
}
