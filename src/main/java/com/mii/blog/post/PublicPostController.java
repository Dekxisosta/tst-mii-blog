package com.mii.blog.post;

import com.mii.blog.common.PageResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class PublicPostController {

  private final PublicPostService posts;

  PublicPostController(PublicPostService posts) {
    this.posts = posts;
  }

  @GetMapping("/posts/{slug}")
  ResponseEntity<PublicPost> read(@PathVariable String slug) {
    return posts.read(slug).map(ResponseEntity::ok).orElseGet(() -> movedTo(slug));
  }

  private ResponseEntity<PublicPost> movedTo(String oldSlug) {
    // A current slug is a-z, 0-9 and hyphens, so it needs no encoding.
    return ResponseEntity.status(HttpStatus.MOVED_PERMANENTLY)
        .location(URI.create("/api/v1/posts/" + posts.currentSlug(oldSlug)))
        .build();
  }

  @GetMapping("/tags")
  List<TagCount> tags() {
    return posts.tags();
  }

  @GetMapping("/posts")
  PageResponse<PostSummary> list(@Valid @ParameterObject PublicPostQuery query) {
    return posts.list(
        query.category(), query.tag(), query.authorName(), query.pageNumber(), query.pageSize());
  }
}
