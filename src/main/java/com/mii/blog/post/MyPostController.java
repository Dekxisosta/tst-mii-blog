package com.mii.blog.post;

import com.mii.blog.common.PageResponse;
import com.mii.blog.security.AccountPrincipal;
import com.mii.blog.security.ApiDocsConfig;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/posts")
@SecurityRequirement(name = ApiDocsConfig.BEARER)
class MyPostController {

  private final OwnPostService posts;

  MyPostController(OwnPostService posts) {
    this.posts = posts;
  }

  @GetMapping
  PageResponse<OwnPostSummary> list(
      @AuthenticationPrincipal AccountPrincipal caller,
      @Valid @ParameterObject OwnPostQuery query) {
    return posts.list(
        caller.getId(),
        query.postStatus(),
        query.onlyDeleted(),
        query.pageNumber(),
        query.pageSize());
  }

  @GetMapping("/{id}")
  PostResponse get(@AuthenticationPrincipal AccountPrincipal caller, @PathVariable UUID id) {
    return posts.get(caller.getId(), id);
  }
}
