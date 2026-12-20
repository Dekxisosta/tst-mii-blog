package com.mii.blog.web;

import com.mii.blog.security.AccountPrincipal;
import com.mii.blog.user.OwnAccountException;
import com.mii.blog.user.Role;
import com.mii.blog.user.UserAdminService;
import com.mii.blog.user.UserNotFoundException;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** The URL rule keeps everyone but admins out, and the service checks again. */
@Controller
class AdminUserPageController {

  private static final int PAGE_SIZE = 20;

  private final UserAdminService admin;

  AdminUserPageController(UserAdminService admin) {
    this.admin = admin;
  }

  @GetMapping("/admin/users")
  String list(
      @AuthenticationPrincipal AccountPrincipal account,
      @RequestParam(defaultValue = "0") String page,
      Model model) {
    model.addAttribute("users", admin.list(pageNumber(page), PAGE_SIZE, null));
    model.addAttribute("currentUserId", account.getId());
    model.addAttribute("roles", Role.values());
    return "admin/users";
  }

  @PostMapping("/admin/users/{id}")
  String change(
      @AuthenticationPrincipal AccountPrincipal account,
      @PathVariable UUID id,
      @RequestParam(required = false) Role role,
      @RequestParam(required = false) Boolean enabled,
      @RequestParam(defaultValue = "0") String page,
      RedirectAttributes redirect) {
    try {
      admin.change(account.getId(), id, role, enabled);
      redirect.addFlashAttribute("successMessage", "Changes saved.");
    } catch (OwnAccountException | UserNotFoundException e) {
      redirect.addFlashAttribute("errorMessage", e.getMessage());
    } catch (AccessDeniedException e) {
      // Another admin took the role away a moment ago, so the list is closed to this user too.
      redirect.addFlashAttribute("errorMessage", "You are no longer an administrator.");
      return "redirect:/profile";
    }
    return "redirect:/admin/users?page=" + pageNumber(page);
  }

  /** Anything that is not a page number means the first page. */
  private static int pageNumber(String page) {
    return page.matches("\\d{1,6}") ? Integer.parseInt(page) : 0;
  }
}
