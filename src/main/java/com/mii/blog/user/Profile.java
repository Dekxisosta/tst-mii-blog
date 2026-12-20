package com.mii.blog.user;

import java.time.Instant;
import java.util.UUID;

/** A user's own account, as returned to that user. */
public record Profile(
    UUID id,
    String username,
    String email,
    String displayName,
    String bio,
    Role role,
    boolean emailVerified,
    Instant createdAt) {}
