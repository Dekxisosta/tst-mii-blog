package com.mii.blog.web;

import com.mii.blog.user.InvalidTokenException;
import com.mii.blog.user.RegistrationService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
class VerifyEmailPageController {

  private final RegistrationService registration;

  VerifyEmailPageController(RegistrationService registration) {
    this.registration = registration;
  }

  /** Only shows the button: mail scanners open links, and must not use the token up. */
  @GetMapping("/verify-email")
  String confirm(@RequestParam(defaultValue = "") String token, Model model) {
    if (token.isBlank()) {
      return "redirect:/verify-email/result?verified=false";
    }
    model.addAttribute("verifyEmailForm", new VerifyEmailForm(token));
    return "account/verify-email";
  }

  @PostMapping("/verify-email")
  String verify(@RequestParam(defaultValue = "") String token) {
    boolean verified = true;
    try {
      registration.verifyEmail(token);
    } catch (InvalidTokenException e) {
      verified = false;
    }
    // Redirect, so that a refresh does not post the used token again.
    return "redirect:/verify-email/result?verified=" + verified;
  }

  /** Says what happened and changes nothing, so it is harmless to open directly. */
  @GetMapping("/verify-email/result")
  String result(@RequestParam(defaultValue = "false") boolean verified, Model model) {
    model.addAttribute("verified", verified);
    return "account/verify-email-result";
  }

  record VerifyEmailForm(String token) {}
}
