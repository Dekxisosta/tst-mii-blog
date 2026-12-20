package com.mii.blog.web;

import com.mii.blog.security.AccountPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Shows the login form; Spring Security handles the post. */
@Controller
class LoginPageController {

  @GetMapping("/login")
  String form(
      @AuthenticationPrincipal AccountPrincipal account,
      @RequestParam(required = false) String error,
      Model model) {
    if (account != null) {
      return "redirect:/profile";
    }
    if (error != null) {
      model.addAttribute("loginError", message(error));
    }
    return "account/login";
  }

  /** Only fixed texts, whatever the address says. Null leaves the page's general message. */
  private static String message(String reason) {
    return switch (reason) {
      case "unverified" ->
          "Confirm your email address first, using the link we sent when you registered.";
      case "disabled" -> "This account is deactivated.";
      case "locked" ->
          "This account is locked for a while after too many failed logins. Try again later.";
      case "limited" -> "Too many attempts. Wait a moment, then try again.";
      default -> null;
    };
  }
}
