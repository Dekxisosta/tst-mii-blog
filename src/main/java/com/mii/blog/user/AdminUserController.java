package com.mii.blog.user;

import com.mii.blog.common.PageResponse;
import com.mii.blog.security.AccountPrincipal;
import com.mii.blog.security.ApiDocsConfig;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/users")
@SecurityRequirement(name = ApiDocsConfig.BEARER)
class AdminUserController {

  private final UserAdminService admin;

  AdminUserController(UserAdminService admin) {
    this.admin = admin;
  }

  @GetMapping
  PageResponse<AdminUser> list(@Valid @ParameterObject UserListQuery query) {
    return admin.list(query.pageNumber(), query.pageSize(), query.sort());
  }

  @PatchMapping("/{id}")
  AdminUser change(
      @AuthenticationPrincipal AccountPrincipal caller,
      @PathVariable UUID id,
      @Valid @RequestBody ChangeUserRequest request) {
    return admin.change(caller.getId(), id, request.newRole(), request.enabled());
  }
}
