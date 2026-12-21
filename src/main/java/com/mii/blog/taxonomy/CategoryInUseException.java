package com.mii.blog.taxonomy;

import com.mii.blog.common.error.DomainException;
import org.springframework.http.HttpStatus;

public class CategoryInUseException extends DomainException {

  public CategoryInUseException() {
    super(
        HttpStatus.CONFLICT,
        "category-in-use",
        "The category still has posts, deleted ones included.");
  }
}
