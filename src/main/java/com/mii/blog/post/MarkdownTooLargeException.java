package com.mii.blog.post;

/** The Markdown expands to more HTML, or nests more deeply, than a post may. */
public class MarkdownTooLargeException extends RuntimeException {

  MarkdownTooLargeException() {
    super("Markdown is too large or too deeply nested");
  }
}
