package com.mii.blog.user;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.mii.blog.security.LoginAttempts;
import com.mii.blog.security.RateLimiter;
import com.mii.blog.security.TokenService;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.TaskExecutor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

class ForgotPasswordTimingTest {

  /**
   * The caller only hands the address over, so its time cannot depend on whether it is registered.
   */
  @Test
  void looksNothingUpBeforeAnswering() {
    UserRepository users = mock(UserRepository.class);
    VerificationTokenService tokens = mock(VerificationTokenService.class);
    TransactionTemplate transaction = mock(TransactionTemplate.class);
    TaskExecutor background = mock(TaskExecutor.class);
    PasswordResetService service =
        new PasswordResetService(
            tokens,
            users,
            mock(PasswordEncoder.class),
            mock(TokenService.class),
            mock(ApplicationEventPublisher.class),
            transaction,
            background,
            mock(RateLimiter.class),
            mock(LoginAttempts.class));

    service.requestReset("someone@example.com");

    verify(background).execute(any());
    verifyNoInteractions(users, tokens, transaction);
  }
}
