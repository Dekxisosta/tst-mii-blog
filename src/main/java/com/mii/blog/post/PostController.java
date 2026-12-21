package com.mii.blog.post;

import com.mii.blog.security.AccountPrincipal;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/posts")
class PostController {

  private final PostService posts;

  PostController(PostService posts) {
    this.posts = posts;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  PostResponse create(
      @AuthenticationPrincipal AccountPrincipal caller, @Valid @RequestBody PostRequest request) {
    return posts.create(caller.getId(), request);
  }

  @PutMapping("/{id}")
  PostResponse update(
      @AuthenticationPrincipal AccountPrincipal caller,
      @PathVariable UUID id,
      @Valid @RequestBody PostRequest request) {
    return posts.update(caller.getId(), id, request);
  }
}
