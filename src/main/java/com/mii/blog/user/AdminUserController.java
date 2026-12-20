package com.mii.blog.user;

import com.mii.blog.common.PageResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/users")
class AdminUserController {

  private final UserAdminService admin;

  AdminUserController(UserAdminService admin) {
    this.admin = admin;
  }

  @GetMapping
  PageResponse<AdminUser> list(@Valid UserListQuery query) {
    return admin.list(query.pageNumber(), query.pageSize(), query.sort());
  }
}
