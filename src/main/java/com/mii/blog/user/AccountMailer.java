package com.mii.blog.user;

import com.mii.blog.common.config.MailExecutorConfig;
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
    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(from);
    message.setTo(event.email());
    message.setSubject("Verify your email for " + siteName);
    message.setText(
        """
        Open this link to verify your email address:

        %s/verify-email?token=%s

        The link works once and expires after 24 hours. If you did not create an account,
        ignore this message.
        """
            .formatted(baseUrl, event.token()));
    try {
      sender.send(message);
    } catch (MailException e) {
      // The exception itself can quote the address, so only its type is logged.
      log.error(
          "Could not send the verification email for user {}: {}",
          event.userId(),
          e.getClass().getSimpleName());
    }
  }
}
