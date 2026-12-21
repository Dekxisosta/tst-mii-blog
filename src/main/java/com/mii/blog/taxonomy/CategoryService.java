package com.mii.blog.taxonomy;

import com.mii.blog.admin.AuditAction;
import com.mii.blog.admin.AuditLog;
import com.mii.blog.common.Slugs;
import com.mii.blog.common.error.InvalidFieldException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Categories: anyone may list them, editors manage them. Callers validate the request first. */
@Service
public class CategoryService {

  private static final Set<String> UNIQUE = Set.of("uq_categories_name", "uq_categories_slug");

  /** The signed-in editor or admin; anyone else's id is refused. */
  private static final String EDITOR = "hasRole('EDITOR') and principal.id == #actorId";

  private final CategoryRepository categories;
  private final CategoryMapper mapper;
  private final AuditLog audit;

  CategoryService(CategoryRepository categories, CategoryMapper mapper, AuditLog audit) {
    this.categories = categories;
    this.mapper = mapper;
    this.audit = audit;
  }

  /** All categories, by name. */
  @Transactional(readOnly = true)
  public List<CategoryResponse> list() {
    return categories.findAll(Sort.by(Sort.Order.by("name").ignoreCase())).stream()
        .map(mapper::toResponse)
        .toList();
  }

  @PreAuthorize(EDITOR)
  @Transactional
  public CategoryResponse create(UUID actorId, CategoryRequest request) {
    String slug = request.slug() != null ? request.slug() : slugOf(request.name());
    Category category = new Category(request.name(), slug, request.description());
    save(category);
    audit.record(actorId, AuditAction.CATEGORY_CREATED, category.getId());
    return mapper.toResponse(category);
  }

  @PreAuthorize(EDITOR)
  @Transactional
  public CategoryResponse update(UUID actorId, UUID id, CategoryRequest request) {
    Category category = categories.lockById(id).orElseThrow(CategoryNotFoundException::new);
    String slug = request.slug() != null ? request.slug() : category.getSlug();
    if (category.change(request.name(), slug, request.description())) {
      save(category);
      audit.record(actorId, AuditAction.CATEGORY_UPDATED, id);
    }
    return mapper.toResponse(category);
  }

  @PreAuthorize(EDITOR)
  @Transactional
  public void delete(UUID actorId, UUID id) {
    Category category = categories.lockById(id).orElseThrow(CategoryNotFoundException::new);
    try {
      categories.delete(category);
      // Flushed here, so that a foreign key that still points at the category fails inside this
      // call.
      categories.flush();
    } catch (DataIntegrityViolationException e) {
      // The database decides, so a post saved at the same moment cannot be left without one.
      if (violates(e, Set.of("fk_posts_category"))) {
        throw new CategoryInUseException();
      }
      throw e;
    }
    audit.record(actorId, AuditAction.CATEGORY_DELETED, id);
  }

  private static String slugOf(String name) {
    return Slugs.fromText(name)
        .orElseThrow(() ->
            new InvalidFieldException(
                "name", "has no letter a-z or digit to build a slug from: give a slug"));
  }

  /** The unique indexes decide, so two requests at the same moment cannot both pass. */
  private void save(Category category) {
    try {
      categories.saveAndFlush(category);
    } catch (DataIntegrityViolationException e) {
      if (violates(e, UNIQUE)) {
        throw new CategoryExistsException();
      }
      throw e;
    }
  }

  private static boolean violates(DataIntegrityViolationException e, Set<String> constraints) {
    return e.getCause() instanceof ConstraintViolationException violation
        && violation.getConstraintName() != null
        && constraints.contains(violation.getConstraintName());
  }
}
