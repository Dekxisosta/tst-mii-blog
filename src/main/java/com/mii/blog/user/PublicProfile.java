package com.mii.blog.user;

import java.time.Instant;

/** What anyone may see of a user: no email, no role. */
public record PublicProfile(String username, String displayName, String bio, Instant createdAt) {}
