package com.mii.blog.post;

import com.mii.blog.common.error.DomainException;
import org.springframework.http.HttpStatus;

public class SlugLockedException extends DomainException {

  SlugLockedException() {
    super(
        HttpStatus.CONFLICT,
        "slug-locked",
        "The slug of a post that has been published cannot be changed.");
  }
}
