package com.mii.blog.admin;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AuditEntryRepository extends JpaRepository<AuditEntry, UUID> {

  List<AuditEntry> findByTargetId(UUID targetId);
}
