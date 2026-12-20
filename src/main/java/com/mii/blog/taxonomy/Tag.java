package com.mii.blog.taxonomy;

import com.mii.blog.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** A tag, identified by its slug. Rows are inserted by {@link TagRepository#insertIfAbsent}. */
@Entity
@Table(name = "tags")
public class Tag extends BaseEntity {

  @Column(nullable = false, length = 50)
  private String name;

  @Column(nullable = false, length = 100)
  private String slug;

  protected Tag() {}

  public String getName() {
    return name;
  }

  public String getSlug() {
    return slug;
  }
}
