package com.mii.blog.taxonomy;

import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Categories: anyone may list them. */
@Service
public class CategoryService {

  private final CategoryRepository categories;
  private final CategoryMapper mapper;

  CategoryService(CategoryRepository categories, CategoryMapper mapper) {
    this.categories = categories;
    this.mapper = mapper;
  }

  /** All categories, by name. */
  @Transactional(readOnly = true)
  public List<CategoryResponse> list() {
    return categories.findAll(Sort.by(Sort.Order.by("name").ignoreCase())).stream()
        .map(mapper::toResponse)
        .toList();
  }
}
