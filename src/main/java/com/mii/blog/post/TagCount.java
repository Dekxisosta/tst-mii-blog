package com.mii.blog.post;

/** A tag with the number of public posts that carry it. */
public record TagCount(String name, String slug, long postCount) {}
