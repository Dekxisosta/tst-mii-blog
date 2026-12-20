package com.mii.blog.user;

import com.mii.blog.common.config.MailExecutorConfig;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Sends the account emails. A failure is logged and does not affect the saved account. */
@Component
class AccountMailer {

  private static final Logger log = LoggerFactory.getLogger(AccountMailer.class);

  private final JavaMailSender sender;
  private final String siteName;
  private final String baseUrl;
  private final String from;

  AccountMailer(
      JavaMailSender sender,
      @Value("${mii.site.name}") String siteName,
      @Value("${mii.site.base-url}") String baseUrl,
      @Value("${mii.mail.from}") String from) {
    this.sender = sender;
    this.siteName = siteName;
    this.baseUrl = baseUrl.replaceAll("/+$", "");
    this.from = from;
  }

  @Async(MailExecutorConfig.MAIL_EXECUTOR)
  @TransactionalEventListener
  void sendVerification(VerificationMailRequested event) {
    send(
        "verification",
        event.userId(),
        event.email(),
        "Verify your email for " + siteName,
        """
        Open this link to verify your email address:

        %s/verify-email?token=%s

        The link works once and expires after 24 hours. If you did not create an account,
        ignore this message.
        """
            .formatted(baseUrl, event.token()));
  }

  @Async(MailExecutorConfig.MAIL_EXECUTOR)
  @TransactionalEventListener
  void sendPasswordReset(PasswordResetMailRequested event) {
    send(
        "password reset",
        event.userId(),
        event.email(),
        "Reset your password for " + siteName,
        """
        Open this link to choose a new password:

        %s/reset-password?token=%s

        The link works once and expires after 30 minutes. If you did not ask for it,
        ignore this message; your password stays as it is.
        """
            .formatted(baseUrl, event.token()));
  }

  private void send(String kind, UUID userId, String to, String subject, String text) {
    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(from);
    message.setTo(to);
    message.setSubject(subject);
    message.setText(text);
    try {
      sender.send(message);
    } catch (MailException e) {
      // The exception itself can quote the address, so only its type is logged.
      log.error(
          "Could not send the {} email for user {}: {}",
          kind,
          userId,
          e.getClass().getSimpleName());
    }
  }
}
