package com.mii.blog.post;

import com.mii.blog.common.error.DomainException;
import org.springframework.http.HttpStatus;

public class SlugTakenException extends DomainException {

  SlugTakenException() {
    super(HttpStatus.CONFLICT, "slug-taken", "Another post has or had this slug.");
  }
}
