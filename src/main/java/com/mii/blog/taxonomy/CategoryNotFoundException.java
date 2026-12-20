package com.mii.blog.taxonomy;

import com.mii.blog.common.error.DomainException;
import org.springframework.http.HttpStatus;

public class CategoryNotFoundException extends DomainException {

  public CategoryNotFoundException() {
    super(HttpStatus.NOT_FOUND, "category-not-found", "There is no such category.");
  }
}
