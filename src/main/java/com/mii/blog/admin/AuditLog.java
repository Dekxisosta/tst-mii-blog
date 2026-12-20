package com.mii.blog.admin;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Records administrative actions. */
@Service
public class AuditLog {

  private final AuditEntryRepository entries;

  AuditLog(AuditEntryRepository entries) {
    this.entries = entries;
  }

  /**
   * Must be called inside the transaction of the change, so that the change and its entry are kept
   * or lost together.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public void record(UUID actorId, AuditAction action, UUID targetId) {
    entries.save(new AuditEntry(actorId, action, targetId));
  }

  /** The actions taken on one target. */
  @Transactional(readOnly = true)
  public List<AuditAction> actionsOn(UUID targetId) {
    return entries.findByTargetId(targetId).stream().map(AuditEntry::getAction).toList();
  }
}
