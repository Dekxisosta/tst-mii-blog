package com.mii.blog.taxonomy;

import com.mii.blog.common.error.DomainException;
import org.springframework.http.HttpStatus;

public class CategoryExistsException extends DomainException {

  public CategoryExistsException() {
    super(
        HttpStatus.CONFLICT,
        "category-exists",
        "A category with this name or slug already exists.");
  }
}
