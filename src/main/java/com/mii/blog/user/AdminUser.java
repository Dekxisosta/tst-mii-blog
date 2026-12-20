package com.mii.blog.user;

import java.time.Instant;
import java.util.UUID;

/** An account as an admin sees it. */
public record AdminUser(
    UUID id,
    String username,
    String email,
    String displayName,
    String bio,
    Role role,
    boolean emailVerified,
    Instant createdAt,
    boolean enabled) {}
