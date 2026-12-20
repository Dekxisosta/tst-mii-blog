package com.mii.blog.taxonomy;

import java.util.UUID;

/** A category as the API shows it. */
public record CategoryResponse(UUID id, String name, String slug, String description) {}
