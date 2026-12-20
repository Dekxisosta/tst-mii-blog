package com.mii.blog.user;

import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(
    componentModel = MappingConstants.ComponentModel.SPRING,
    unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface UserMapper {

  Profile toProfile(User user);

  AdminUser toAdminUser(User user);

  PublicProfile toPublicProfile(User user);
}
