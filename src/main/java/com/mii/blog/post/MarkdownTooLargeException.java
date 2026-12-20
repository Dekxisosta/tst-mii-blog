package com.mii.blog.post;

/** The Markdown expands to more HTML than a post may hold. */
public class MarkdownTooLargeException extends RuntimeException {

  MarkdownTooLargeException() {
    super("Markdown renders to too much HTML");
  }
}
