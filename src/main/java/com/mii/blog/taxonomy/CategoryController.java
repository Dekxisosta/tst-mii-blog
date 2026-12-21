package com.mii.blog.taxonomy;

import com.mii.blog.security.AccountPrincipal;
import com.mii.blog.security.ApiDocsConfig;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/categories")
class CategoryController {

  private final CategoryService categories;

  CategoryController(CategoryService categories) {
    this.categories = categories;
  }

  @GetMapping
  List<CategoryResponse> list() {
    return categories.list();
  }

  @SecurityRequirement(name = ApiDocsConfig.BEARER)
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  CategoryResponse create(
      @AuthenticationPrincipal AccountPrincipal caller,
      @Valid @RequestBody CategoryRequest request) {
    return categories.create(caller.getId(), request);
  }

  @SecurityRequirement(name = ApiDocsConfig.BEARER)
  @PutMapping("/{id}")
  CategoryResponse update(
      @AuthenticationPrincipal AccountPrincipal caller,
      @PathVariable UUID id,
      @Valid @RequestBody CategoryRequest request) {
    return categories.update(caller.getId(), id, request);
  }

  @SecurityRequirement(name = ApiDocsConfig.BEARER)
  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void delete(@AuthenticationPrincipal AccountPrincipal caller, @PathVariable UUID id) {
    categories.delete(caller.getId(), id);
  }
}
