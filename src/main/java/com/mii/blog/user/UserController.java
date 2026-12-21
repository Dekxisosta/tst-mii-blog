package com.mii.blog.user;

import com.mii.blog.security.AccountPrincipal;
import com.mii.blog.security.ApiDocsConfig;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
class UserController {

  private final ProfileService profiles;

  UserController(ProfileService profiles) {
    this.profiles = profiles;
  }

  @SecurityRequirement(name = ApiDocsConfig.BEARER)
  @GetMapping("/me")
  Profile me(@AuthenticationPrincipal AccountPrincipal account) {
    return profiles.find(account.getId());
  }

  @GetMapping("/{username}")
  PublicProfile publicProfile(@PathVariable String username) {
    return profiles.findPublic(username);
  }

  @SecurityRequirement(name = ApiDocsConfig.BEARER)
  @PutMapping("/me")
  Profile update(
      @AuthenticationPrincipal AccountPrincipal account,
      @Valid @RequestBody UpdateProfileRequest request) {
    return profiles.update(account.getId(), request);
  }
}
