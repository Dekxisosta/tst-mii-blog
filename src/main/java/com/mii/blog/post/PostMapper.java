package com.mii.blog.post;

import com.mii.blog.taxonomy.Tag;
import java.util.List;
import java.util.Set;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(
    componentModel = MappingConstants.ComponentModel.SPRING,
    unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface PostMapper {

  @Mapping(target = "authorUsername", source = "author.username")
  @Mapping(target = "categoryId", source = "category.id")
  PostResponse toResponse(Post post);

  OwnPostSummary toSummary(OwnPostRow row, List<String> tags);

  default List<String> names(Set<Tag> tags) {
    return tags.stream().map(Tag::getName).sorted(String.CASE_INSENSITIVE_ORDER).toList();
  }
}
