package com.mii.blog.post;

import java.time.Instant;
import java.util.UUID;

/** An earlier text of a post, and who saved it. */
public record RevisionResponse(
    UUID id, String editorUsername, String title, String contentMd, Instant createdAt) {}
