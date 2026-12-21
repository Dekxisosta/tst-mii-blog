package com.mii.blog.post;

import com.mii.blog.common.PageResponse;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What anyone may read, signed in or not. Only posts that are published and not deleted exist here,
 * for their authors too.
 */
@Service
@Transactional(readOnly = true)
public class PublicPostService {

  private final PostRepository posts;

  PublicPostService(PostRepository posts) {
    this.posts = posts;
  }

  /**
   * The latest publication first.
   *
   * @param category slug, {@code null} for any
   * @param tag slug, {@code null} for any
   * @param author username, {@code null} for any
   */
  public PageResponse<PostSummary> list(
      String category, String tag, String author, int page, int size) {
    Sort order = Sort.by(Sort.Order.desc("publishedAt"), Sort.Order.desc("id"));
    Page<PublicPostRow> rows =
        posts.findPublic(category, tag, author, PageRequest.of(page, size, order));
    Map<UUID, List<PostSummary.Link>> tags = tagsOf(rows.map(PublicPostRow::id).getContent());
    return PageResponse.of(
        rows, row -> PostSummary.of(row, tags.getOrDefault(row.id(), List.of())));
  }

  /** One query for the tags of all the posts. */
  private Map<UUID, List<PostSummary.Link>> tagsOf(Collection<UUID> postIds) {
    return posts.findPublicTags(postIds).stream()
        .collect(
            Collectors.groupingBy(
                PublicPostTag::postId,
                Collectors.mapping(
                    tag -> new PostSummary.Link(tag.name(), tag.slug()), Collectors.toList())));
  }
}
