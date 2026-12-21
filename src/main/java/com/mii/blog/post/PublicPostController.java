package com.mii.blog.post;

import com.mii.blog.common.PageResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class PublicPostController {

  private final PublicPostService posts;

  PublicPostController(PublicPostService posts) {
    this.posts = posts;
  }

  @GetMapping("/posts")
  PageResponse<PostSummary> list(@Valid PublicPostQuery query) {
    return posts.list(
        query.category(), query.tag(), query.authorName(), query.pageNumber(), query.pageSize());
  }
}
