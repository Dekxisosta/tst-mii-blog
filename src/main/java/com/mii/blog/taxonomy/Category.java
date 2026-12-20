package com.mii.blog.taxonomy;

import com.mii.blog.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Objects;

@Entity
@Table(name = "categories")
public class Category extends BaseEntity {

  @Column(nullable = false, length = 100)
  private String name;

  @Column(nullable = false, length = 100)
  private String slug;

  @Column(length = 500)
  private String description;

  protected Category() {}

  Category(String name, String slug, String description) {
    this.name = name;
    this.slug = slug;
    this.description = description;
  }

  /** Takes the new values and tells whether any of them differs. */
  boolean change(String newName, String newSlug, String newDescription) {
    if (name.equals(newName)
        && slug.equals(newSlug)
        && Objects.equals(description, newDescription)) {
      return false;
    }
    name = newName;
    slug = newSlug;
    description = newDescription;
    return true;
  }

  public String getName() {
    return name;
  }

  public String getSlug() {
    return slug;
  }

  public String getDescription() {
    return description;
  }
}
