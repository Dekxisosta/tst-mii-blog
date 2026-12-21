package com.mii.blog.post;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.Instant;

/**
 * A change of status, and of nothing else.
 *
 * @param publishAt when to publish; only read for SCHEDULED
 * @param version the version the caller saw
 */
public record StatusRequest(
    @NotNull(message = "is required")
        @Pattern(
            regexp = "DRAFT|SCHEDULED|PUBLISHED|ARCHIVED",
            message = "must be DRAFT, SCHEDULED, PUBLISHED or ARCHIVED")
        String status,
    Instant publishAt,
    @NotNull(message = "is required") @PositiveOrZero(message = "must not be negative")
        Long version) {}
