package com.mii.blog.user;

import jakarta.validation.Validator;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the first admin from the environment, only while there is none. */
@Component
class AdminBootstrap implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

  private final UserRepository users;
  private final PasswordEncoder passwords;
  private final Validator validator;
  private final String username;
  private final String email;
  private final String password;

  AdminBootstrap(
      UserRepository users,
      PasswordEncoder passwords,
      Validator validator,
      @Value("${mii.bootstrap.admin.username:}") String username,
      @Value("${mii.bootstrap.admin.email:}") String email,
      @Value("${mii.bootstrap.admin.password:}") String password) {
    this.users = users;
    this.passwords = passwords;
    this.validator = validator;
    this.username = username;
    this.email = email;
    this.password = password;
  }

  @Override
  public void run(ApplicationArguments args) {
    boolean configured = !(username.isBlank() && email.isBlank() && password.isBlank());
    if (!configured || users.existsByRole(Role.ADMIN)) {
      return;
    }
    RegisterRequest request = new RegisterRequest(username, email, password);
    String invalid =
        validator.validate(request).stream()
            .map(violation -> violation.getPropertyPath().toString())
            .distinct()
            .sorted()
            .collect(Collectors.joining(", "));
    if (!invalid.isEmpty()) {
      // Names the settings only, never their values.
      throw new IllegalStateException("MII_BOOTSTRAP_ADMIN settings are not valid: " + invalid);
    }
    // An existing account is never promoted: anyone could have registered that name first.
    if (users.existsByUsername(User.normalize(username))
        || users.existsByEmail(User.normalize(email))) {
      throw new IllegalStateException(
          "The MII_BOOTSTRAP_ADMIN username or email already belongs to an account");
    }
    User admin = new User(username, email, passwords.encode(password));
    admin.setRole(Role.ADMIN);
    admin.setEmailVerified(true);
    users.save(admin);
    log.info("Created the first admin account");
  }
}
