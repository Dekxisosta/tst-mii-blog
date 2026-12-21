package com.mii.blog.post;

import com.mii.blog.common.PageResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reading posts for those who write them: drafts and deleted posts included. */
@Service
@Transactional(readOnly = true)
public class OwnPostService {

  private static final String AUTHOR = "hasRole('AUTHOR') and principal.id == #actorId";

  private final PostRepository posts;
  private final PostAccess access;
  private final PostMapper mapper;
  private final PostRevisionRepository revisions;

  OwnPostService(
      PostRepository posts,
      PostAccess access,
      PostMapper mapper,
      PostRevisionRepository revisions) {
    this.posts = posts;
    this.access = access;
    this.mapper = mapper;
    this.revisions = revisions;
  }

  /** The earlier texts of a post, the latest first, for its author or an editor. */
  @PreAuthorize(AUTHOR)
  public List<RevisionResponse> revisions(UUID actorId, UUID id) {
    access.require(actorId, id);
    return revisions.findByPost(id);
  }

  /**
   * The caller's own posts, the latest change first.
   *
   * @param status {@code null} for any
   * @param deleted whether to list the deleted posts instead of the others
   */
  @PreAuthorize(AUTHOR)
  public PageResponse<OwnPostSummary> list(
      UUID actorId, PostStatus status, boolean deleted, int page, int size) {
    Sort order = Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("id"));
    Page<OwnPostRow> rows =
        posts.findOwn(actorId, status, deleted, PageRequest.of(page, size, order));
    // One query for the tags of the whole page.
    Map<UUID, List<String>> tags =
        posts.findTagNames(rows.map(OwnPostRow::id).getContent()).stream()
            .collect(
                Collectors.groupingBy(
                    PostTagName::postId,
                    Collectors.mapping(PostTagName::name, Collectors.toList())));
    return PageResponse.of(
        rows, row -> mapper.toSummary(row, tags.getOrDefault(row.id(), List.of())));
  }

  /** One post with its content, for its author or an editor. */
  @PreAuthorize(AUTHOR)
  public PostResponse get(UUID actorId, UUID id) {
    return mapper.toResponse(access.require(actorId, id));
  }
}
