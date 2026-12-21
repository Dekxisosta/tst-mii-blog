package com.mii.blog.post;

import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Who may act on which post: its author, and editors and admins on any. */
@Component
class PostAccess {

  private final PostRepository posts;
  private final RoleHierarchy roles;

  PostAccess(PostRepository posts, RoleHierarchy roles) {
    this.posts = posts;
    this.roles = roles;
  }

  /**
   * The post, deleted or not, when the caller may act on it. The caller's own role is checked
   * before this.
   *
   * @throws PostNotFoundException also for another author's post that is not public, so that its
   *     existence is not given away
   * @throws AccessDeniedException for another author's public post
   */
  Post require(UUID actorId, UUID id) {
    Post post = posts.findById(id).orElseThrow(PostNotFoundException::new);
    if (post.getAuthor().getId().equals(actorId) || isEditor()) {
      return post;
    }
    if (post.isPublic()) {
      throw new AccessDeniedException("Not the author of the post");
    }
    throw new PostNotFoundException();
  }

  private boolean isEditor() {
    Authentication caller = SecurityContextHolder.getContext().getAuthentication();
    return roles.getReachableGrantedAuthorities(caller.getAuthorities()).stream()
        .anyMatch(authority -> "ROLE_EDITOR".equals(authority.getAuthority()));
  }
}
