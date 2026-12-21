package com.mii.blog.post;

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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/posts")
@SecurityRequirement(name = ApiDocsConfig.BEARER)
class PostController {

  private final PostService posts;
  private final PostLifecycleService lifecycle;
  private final OwnPostService reading;

  PostController(PostService posts, PostLifecycleService lifecycle, OwnPostService reading) {
    this.posts = posts;
    this.lifecycle = lifecycle;
    this.reading = reading;
  }

  @GetMapping("/{id}/revisions")
  List<RevisionResponse> revisions(
      @AuthenticationPrincipal AccountPrincipal caller, @PathVariable UUID id) {
    return reading.revisions(caller.getId(), id);
  }

  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void delete(@AuthenticationPrincipal AccountPrincipal caller, @PathVariable UUID id) {
    lifecycle.delete(caller.getId(), id);
  }

  @PostMapping("/{id}/restore")
  PostResponse restore(@AuthenticationPrincipal AccountPrincipal caller, @PathVariable UUID id) {
    return lifecycle.restore(caller.getId(), id);
  }

  @PatchMapping("/{id}/status")
  PostResponse changeStatus(
      @AuthenticationPrincipal AccountPrincipal caller,
      @PathVariable UUID id,
      @Valid @RequestBody StatusRequest request) {
    return lifecycle.changeStatus(caller.getId(), id, request);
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
