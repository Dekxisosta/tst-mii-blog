package com.mii.blog.security;

import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Loads accounts, by login name for sign-in and by id on every later request. */
@Service
class AccountService implements UserDetailsService {

  private final UserRepository users;

  AccountService(UserRepository users) {
    this.users = users;
  }

  @Override
  public AccountPrincipal loadUserByUsername(String login) {
    Optional<User> user = Optional.empty();
    // PostgreSQL cannot take a NUL character, and no account has one.
    if (login.indexOf('\0') < 0) {
      String name = User.normalize(login);
      // Usernames cannot contain '@', so the two never collide.
      user = name.contains("@") ? users.findByEmail(name) : users.findByUsername(name);
    }
    return user.map(AccountPrincipal::new)
        .orElseThrow(() -> new UsernameNotFoundException("No such account"));
  }

  Optional<UUID> findId(String login) {
    try {
      return Optional.of(loadUserByUsername(login).getId());
    } catch (UsernameNotFoundException e) {
      return Optional.empty();
    }
  }

  /** The account as it is now, if it may still be signed in. */
  Optional<AccountPrincipal> findActive(UUID id) {
    return users
        .findById(id)
        .filter(user -> user.isEnabled() && user.isEmailVerified())
        .map(user -> {
          AccountPrincipal principal = new AccountPrincipal(user);
          principal.eraseCredentials();
          return principal;
        });
  }
}
