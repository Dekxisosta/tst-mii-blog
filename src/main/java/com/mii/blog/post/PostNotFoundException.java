package com.mii.blog.post;

import com.mii.blog.common.error.DomainException;
import org.springframework.http.HttpStatus;

public class PostNotFoundException extends DomainException {

  PostNotFoundException() {
    super(HttpStatus.NOT_FOUND, "post-not-found", "There is no such post.");
  }
}
