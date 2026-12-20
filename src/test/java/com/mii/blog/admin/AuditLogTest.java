package com.mii.blog.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class AuditLogTest extends PostgresTest {

  @Autowired private AuditLog audit;
  @Autowired private AuditEntryRepository entries;
  @Autowired private UserRepository users;
  @Autowired private TransactionTemplate transaction;

  @Test
  void writesAnEntryInTheTransactionOfTheChange() {
    UUID actor = actor();
    UUID target = UUID.randomUUID();

    transaction.executeWithoutResult(
        status -> audit.record(actor, AuditAction.USER_DEACTIVATED, target));

    AuditEntry entry = entries.findByTargetId(target).getFirst();
    assertThat(entry.getActorId()).isEqualTo(actor);
    assertThat(entry.getTargetType()).isEqualTo("USER");
    assertThat(entry.getCreatedAt()).isNotNull();
  }

  @Test
  void isLostWithTheChange() {
    UUID actor = actor();
    UUID target = UUID.randomUUID();

    transaction.executeWithoutResult(status -> {
      audit.record(actor, AuditAction.USER_DEACTIVATED, target);
      status.setRollbackOnly();
    });

    assertThat(audit.actionsOn(target)).isEmpty();
  }

  @Test
  void refusesToWriteOutsideATransaction() {
    assertThatThrownBy(
            () -> audit.record(UUID.randomUUID(), AuditAction.USER_ACTIVATED, UUID.randomUUID()))
        .isInstanceOf(IllegalTransactionStateException.class);
  }

  private UUID actor() {
    String name = "audit_" + UUID.randomUUID().toString().substring(0, 8);
    return users.save(new User(name, name + "@example.com", "hash")).getId();
  }
}
