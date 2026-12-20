package com.mii.blog.user;

import com.mii.blog.security.TokenService;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Resets a forgotten password. Callers validate the input first. */
@Service
public class PasswordResetService {

  private final VerificationTokenService tokens;
  private final UserRepository users;
  private final PasswordEncoder passwords;
  private final TokenService signIns;

  PasswordResetService(
      VerificationTokenService tokens,
      UserRepository users,
      PasswordEncoder passwords,
      TokenService signIns) {
    this.tokens = tokens;
    this.users = users;
    this.passwords = passwords;
    this.signIns = signIns;
  }

  /**
   * Sets a new password and ends every sign-in of the account. The link proves access to the
   * mailbox, so the email counts as verified too.
   */
  @Transactional
  public void reset(String token, String password) {
    UUID userId = tokens.consume(token, TokenType.PASSWORD_RESET);
    User user = users.findById(userId).orElseThrow();
    if (!user.isEnabled()) {
      throw new InvalidTokenException();
    }
    user.changePassword(passwords.encode(password));
    user.setEmailVerified(true);
    signIns.revokeAll(userId);
  }
}
