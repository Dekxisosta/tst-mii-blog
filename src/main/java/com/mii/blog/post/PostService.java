package com.mii.blog.post;

import com.mii.blog.admin.AuditAction;
import com.mii.blog.admin.AuditLog;
import com.mii.blog.common.Slugs;
import com.mii.blog.common.error.InvalidFieldException;
import com.mii.blog.taxonomy.Category;
import com.mii.blog.taxonomy.CategoryRepository;
import com.mii.blog.taxonomy.Tag;
import com.mii.blog.taxonomy.TagService;
import com.mii.blog.user.UserRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writing posts. Roles and ownership are checked here, so that every caller gets the same rules.
 * Callers validate the request first.
 */
@Service
public class PostService {

  /** The signed-in author, editor or admin; anyone else's id is refused. */
  private static final String AUTHOR = "hasRole('AUTHOR') and principal.id == #actorId";

  private static final int REVISIONS_KEPT = 20;

  /** No post has this id. */
  private static final UUID NO_POST = new UUID(0, 0);

  private final PostRepository posts;
  private final CategoryRepository categories;
  private final TagService tagService;
  private final UserRepository users;
  private final MarkdownRenderer markdown;
  private final PostMapper mapper;
  private final PostAccess access;
  private final PostSlugHistoryRepository history;
  private final AuditLog audit;
  private final PostRevisionRepository revisions;

  PostService(
      PostRepository posts,
      CategoryRepository categories,
      TagService tagService,
      UserRepository users,
      MarkdownRenderer markdown,
      PostMapper mapper,
      PostAccess access,
      PostSlugHistoryRepository history,
      AuditLog audit,
      PostRevisionRepository revisions) {
    this.revisions = revisions;
    this.posts = posts;
    this.categories = categories;
    this.tagService = tagService;
    this.users = users;
    this.markdown = markdown;
    this.mapper = mapper;
    this.access = access;
    this.history = history;
    this.audit = audit;
  }

  /** A new draft of the caller's. */
  @PreAuthorize(AUTHOR)
  @Transactional
  public PostResponse create(UUID actorId, PostRequest request) {
    String html = render(request.contentMd());
    Category category = category(request.categoryId());
    // Before the slug lock: saving a new tag may wait for another post that is saving the same.
    List<Tag> tags = tagService.findOrCreate(request.tags());

    posts.lockSlugs();
    String slug =
        request.slug() != null
            ? requireFree(request.slug(), NO_POST)
            : freeSlug(Slugs.fromTitle(request.title()));

    Post post = new Post(users.getReferenceById(actorId), slug);
    post.write(request.title(), request.excerpt(), category, tags);
    post.writeContent(request.contentMd(), html);
    save(post);
    recordRevision(actorId, post);
    return mapper.toResponse(post);
  }

  /**
   * Replaces what an author writes. A change that changes nothing keeps the version.
   *
   * @throws StaleVersionException when the post is no longer the version that was edited
   * @throws SlugLockedException when another slug is given for a post that has been published
   */
  @PreAuthorize(AUTHOR)
  @Transactional
  public PostResponse update(UUID actorId, UUID id, PostRequest request) {
    Post post = access.require(actorId, id);
    if (post.getDeletedAt() != null) {
      throw new PostNotFoundException();
    }
    if (request.version() == null) {
      throw new InvalidFieldException("version", "is required");
    }
    if (request.version() != post.getVersion()) {
      throw new StaleVersionException();
    }

    boolean newContent = !request.contentMd().equals(post.getContentMd());
    String html = newContent ? render(request.contentMd()) : null;
    Category category = category(request.categoryId());
    List<Tag> tags = tagService.findOrCreate(request.tags());
    String oldSlug = post.getSlug();
    boolean newSlug = request.slug() != null && !request.slug().equals(oldSlug);
    if (newSlug) {
      if (post.getPublishedAt() != null) {
        throw new SlugLockedException();
      }
      posts.lockSlugs();
      requireFree(request.slug(), id);
    }

    boolean newText = newContent || !request.title().equals(post.getTitle());
    boolean changed =
        newText
            || newSlug
            || !Objects.equals(request.excerpt(), post.getExcerpt())
            || !category.getId().equals(post.getCategory().getId())
            || !post.getTags().equals(Set.copyOf(tags));
    if (!changed) {
      return mapper.toResponse(post);
    }

    post.write(request.title(), request.excerpt(), category, tags);
    if (newContent) {
      post.writeContent(request.contentMd(), html);
    }
    if (newSlug) {
      post.changeSlug(request.slug());
    }
    save(post);
    // After the save, so that a stale change records nothing.
    if (newText) {
      recordRevision(actorId, post);
    }
    if (newSlug) {
      // A post may take back a slug of its own, which then is no longer an old one.
      history.deleteByPostIdAndOldSlug(id, request.slug());
      history.save(new PostSlugHistory(id, oldSlug));
    }
    if (!post.getAuthor().getId().equals(actorId)) {
      audit.record(actorId, AuditAction.POST_UPDATED, id);
    }
    return mapper.toResponse(post);
  }

  /** Called while the post row is locked by its save, so two writers cannot pass the limit. */
  private void recordRevision(UUID editorId, Post post) {
    revisions.save(new PostRevision(post.getId(), editorId, post.getTitle(), post.getContentMd()));
    revisions.prune(post.getId(), REVISIONS_KEPT);
  }

  private String render(String contentMd) {
    try {
      return markdown.render(contentMd);
    } catch (MarkdownTooLargeException e) {
      throw new InvalidFieldException("contentMd", "is too large or too deeply formatted");
    }
  }

  private Category category(UUID id) {
    return categories.findById(id).orElseThrow(PostService::unknownCategory);
  }

  private static InvalidFieldException unknownCategory() {
    return new InvalidFieldException("categoryId", "is not a category");
  }

  private String requireFree(String slug, UUID postId) {
    if (posts.isSlugTaken(slug, postId)) {
      throw new SlugTakenException();
    }
    return slug;
  }

  /** The slug itself, or with the first number from 2 that makes it free. */
  private String freeSlug(String base) {
    // Short enough to begin every numbered form of a long slug too.
    String stem = base.substring(0, Math.min(base.length(), Slugs.MAX_LENGTH - 10));
    Set<String> used = new HashSet<>(posts.slugsStartingWith(stem));
    String slug = base;
    for (int number = 2; used.contains(slug); number++) {
      String suffix = "-" + number;
      String head = base.substring(0, Math.min(base.length(), Slugs.MAX_LENGTH - suffix.length()));
      slug = (head.endsWith("-") ? head.substring(0, head.length() - 1) : head) + suffix;
    }
    return slug;
  }

  private void save(Post post) {
    try {
      posts.saveAndFlush(post);
    } catch (OptimisticLockingFailureException e) {
      // Another change was committed after this one read the post.
      throw new StaleVersionException();
    } catch (DataIntegrityViolationException e) {
      // The category was deleted while the post was being saved.
      if (e.getCause() instanceof ConstraintViolationException violation
          && "fk_posts_category".equals(violation.getConstraintName())) {
        throw unknownCategory();
      }
      throw e;
    }
  }
}
