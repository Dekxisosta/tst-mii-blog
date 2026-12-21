package com.mii.blog.post;

import com.mii.blog.common.BaseEntity;
import com.mii.blog.taxonomy.Category;
import com.mii.blog.taxonomy.Tag;
import com.mii.blog.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "posts")
public class Post extends BaseEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "author_id", nullable = false, updatable = false)
  private User author;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "category_id", nullable = false)
  private Category category;

  @ManyToMany
  @JoinTable(
      name = "post_tags",
      joinColumns = @JoinColumn(name = "post_id"),
      inverseJoinColumns = @JoinColumn(name = "tag_id"))
  private Set<Tag> tags = new HashSet<>();

  @Column(nullable = false, length = 200)
  private String title;

  @Column(nullable = false, length = 100)
  private String slug;

  @Column(length = 500)
  private String excerpt;

  @Column(nullable = false)
  private String contentMd;

  @Column(nullable = false)
  private String contentHtml;

  @Column(nullable = false)
  private int readingTimeMinutes;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private PostStatus status = PostStatus.DRAFT;

  private Instant publishAt;

  private Instant publishedAt;

  // Counted by a query of its own, so that an edit never writes an old number back.
  @Column(nullable = false, updatable = false)
  private long viewCount;

  private Instant deletedAt;

  @Version private long version;

  protected Post() {}

  /** A new draft. */
  Post(User author, String slug) {
    this.author = author;
    this.slug = slug;
  }

  void write(String newTitle, String newExcerpt, Category newCategory, Collection<Tag> newTags) {
    title = newTitle;
    excerpt = newExcerpt;
    category = newCategory;
    tags.retainAll(newTags);
    tags.addAll(newTags);
  }

  /** The Markdown together with what was made from it, so that the two cannot drift apart. */
  void writeContent(String markdown, String html) {
    contentMd = markdown;
    contentHtml = html;
    readingTimeMinutes = ReadingTime.minutes(html);
  }

  void changeSlug(String newSlug) {
    slug = newSlug;
  }

  /**
   * @param newPublishAt only for SCHEDULED, otherwise {@code null}
   * @param now when a first publication happens; a later one keeps the first date
   */
  void changeStatus(PostStatus newStatus, Instant newPublishAt, Instant now) {
    status = newStatus;
    publishAt = newPublishAt;
    if (newStatus == PostStatus.PUBLISHED && publishedAt == null) {
      publishedAt = now;
    }
  }

  public User getAuthor() {
    return author;
  }

  public Category getCategory() {
    return category;
  }

  public Set<Tag> getTags() {
    return tags;
  }

  public String getTitle() {
    return title;
  }

  public String getSlug() {
    return slug;
  }

  public String getExcerpt() {
    return excerpt;
  }

  public String getContentMd() {
    return contentMd;
  }

  public String getContentHtml() {
    return contentHtml;
  }

  public int getReadingTimeMinutes() {
    return readingTimeMinutes;
  }

  public PostStatus getStatus() {
    return status;
  }

  public Instant getPublishAt() {
    return publishAt;
  }

  public Instant getPublishedAt() {
    return publishedAt;
  }

  public long getViewCount() {
    return viewCount;
  }

  public Instant getDeletedAt() {
    return deletedAt;
  }

  public long getVersion() {
    return version;
  }

  /** Public endpoints show a post only while this holds. */
  public boolean isPublic() {
    return status == PostStatus.PUBLISHED && deletedAt == null;
  }
}
