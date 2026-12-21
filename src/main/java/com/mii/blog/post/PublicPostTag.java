package com.mii.blog.post;

import java.util.UUID;

/** One tag of one post, for reading the tags of a whole page at once. */
public record PublicPostTag(UUID postId, String name, String slug) {}
