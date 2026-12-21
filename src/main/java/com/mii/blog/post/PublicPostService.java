package com.mii.blog.post;

import com.mii.blog.common.PageResponse;
import com.mii.blog.common.Slugs;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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

  /**
   * The public post with this slug, counted as viewed; empty when there is none.
   *
   * @see #currentSlug for a slug that the post had before
   */
  @Transactional
  public Optional<PublicPost> read(String slug) {
    if (!canBeSlug(slug) || posts.countView(slug) == 0) {
      return Optional.empty();
    }
    PublicPostRow row = posts.findPublicBySlug(slug).orElseThrow(PostNotFoundException::new);
    PostSummary summary =
        PostSummary.of(row, tagsOf(List.of(row.id())).getOrDefault(row.id(), List.of()));
    return Optional.of(PublicPost.of(summary, posts.findContentHtml(row.id())));
  }

  /**
   * Where the post that had this slug is now.
   *
   * @throws PostNotFoundException when no public post had it, whoever asks
   */
  public String currentSlug(String oldSlug) {
    if (!canBeSlug(oldSlug)) {
      throw new PostNotFoundException();
    }
    return posts.findPublicSlugByOldSlug(oldSlug).orElseThrow(PostNotFoundException::new);
  }

  /** By name. A tag that no public post carries is not listed. */
  public List<TagCount> tags() {
    return posts.countPublicTags();
  }

  private static boolean canBeSlug(String text) {
    // The length first: matching a very long text against the slug pattern can exhaust the stack.
    return text.length() <= Slugs.MAX_LENGTH && Slugs.isValid(text);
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
