package com.mii.blog.taxonomy;

import com.mii.blog.common.Slugs;
import com.mii.blog.common.error.InvalidFieldException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tags are created on the fly when a post is saved. */
@Service
public class TagService {

  static final int MAX_PER_POST = 50;
  static final int MAX_NAME_LENGTH = 50;

  private static final Pattern CONTROL = Pattern.compile("\\p{Cc}");

  private final TagRepository tags;

  TagService(TagRepository tags) {
    this.tags = tags;
  }

  /**
   * The tags with these names, creating the missing ones. Names that give the same slug are one
   * tag, and an existing tag keeps the name it has.
   *
   * @param names {@code null} for none
   * @return one tag per slug, in the order the names were given
   * @throws InvalidFieldException for field {@code tags}, when a name or their number is not valid
   */
  @PreAuthorize("hasRole('AUTHOR')")
  @Transactional
  public List<Tag> findOrCreate(Collection<String> names) {
    Map<String, String> bySlug = parse(names);
    if (bySlug.isEmpty()) {
      return List.of();
    }
    // Always in the same order, so that two posts with the same new tags cannot deadlock.
    bySlug.keySet().stream()
        .sorted()
        .forEach(slug -> tags.insertIfAbsent(UUID.randomUUID(), bySlug.get(slug), slug));
    Map<String, Tag> found =
        tags.findBySlugIn(bySlug.keySet()).stream()
            .collect(Collectors.toMap(Tag::getSlug, Function.identity()));
    return bySlug.keySet().stream().map(found::get).toList();
  }

  /** Slug to trimmed name; the first spelling of a slug wins. */
  private static Map<String, String> parse(Collection<String> names) {
    Map<String, String> bySlug = new LinkedHashMap<>();
    if (names == null) {
      return bySlug;
    }
    for (String raw : names) {
      String name = raw == null ? "" : raw.strip();
      if (name.isEmpty() || name.length() > MAX_NAME_LENGTH || CONTROL.matcher(name).find()) {
        throw invalid("each tag needs 1 to 50 characters, without control characters");
      }
      String slug =
          Slugs.fromText(name).orElseThrow(() -> invalid("each tag needs a letter a-z or a digit"));
      bySlug.putIfAbsent(slug, name);
      if (bySlug.size() > MAX_PER_POST) {
        throw invalid("at most 50 tags");
      }
    }
    return bySlug;
  }

  private static InvalidFieldException invalid(String problem) {
    return new InvalidFieldException("tags", problem);
  }
}
