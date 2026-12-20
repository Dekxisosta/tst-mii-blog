package com.mii.blog.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

@ExtendWith(OutputCaptureExtension.class)
class AccountMailerTest {

  private final JavaMailSender sender = mock(JavaMailSender.class);
  private final AccountMailer mailer =
      new AccountMailer(sender, "mii-blog", "https://blog.example/", "no-reply@blog.example");
  private final VerificationMailRequested event =
      new VerificationMailRequested(UUID.randomUUID(), "ada@example.com", "secret-token");

  @Test
  void sendsATextMailWithTheVerificationLink() {
    mailer.sendVerification(event);

    ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
    verify(sender).send(sent.capture());
    assertThat(sent.getValue().getTo()).containsExactly("ada@example.com");
    assertThat(sent.getValue().getFrom()).isEqualTo("no-reply@blog.example");
    assertThat(sent.getValue().getText())
        .contains("https://blog.example/verify-email?token=secret-token");
  }

  @Test
  void logsAFailureWithoutAddressOrToken(CapturedOutput output) {
    doThrow(new MailSendException("Rejected ada@example.com secret-token"))
        .when(sender)
        .send(any(SimpleMailMessage.class));

    mailer.sendVerification(event);

    assertThat(output.getAll())
        .contains("Could not send the verification email", "MailSendException")
        .doesNotContain("ada@example.com", "secret-token");
    assertThat(event.toString()).doesNotContain("ada@example.com", "secret-token");
  }
}
