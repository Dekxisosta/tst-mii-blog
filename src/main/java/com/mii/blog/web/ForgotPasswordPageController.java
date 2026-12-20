package com.mii.blog.web;

import com.mii.blog.security.RateLimit;
import com.mii.blog.security.RateLimiter;
import com.mii.blog.security.TooManyRequestsException;
import com.mii.blog.user.ForgotPasswordRequest;
import com.mii.blog.user.PasswordResetService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

@Controller
class ForgotPasswordPageController {

  private static final String VIEW = "account/forgot-password";

  private final PasswordResetService passwordReset;
  private final RateLimiter limiter;

  ForgotPasswordPageController(PasswordResetService passwordReset, RateLimiter limiter) {
    this.passwordReset = passwordReset;
    this.limiter = limiter;
  }

  @GetMapping("/forgot-password")
  String form(Model model) {
    model.addAttribute("forgotPasswordForm", new ForgotPasswordRequest(""));
    return VIEW;
  }

  @PostMapping("/forgot-password")
  String send(
      @Valid @ModelAttribute("forgotPasswordForm") ForgotPasswordRequest form,
      BindingResult errors,
      HttpServletRequest request,
      HttpServletResponse response) {
    if (errors.hasErrors()) {
      return VIEW;
    }
    try {
      // After validation, as in the API, so that typing mistakes do not use up the limit.
      limiter.check(RateLimit.FORGOT_PASSWORD, request);
      // Also limited per email, registered or not, so neither answer tells which it is.
      passwordReset.requestReset(form.email());
    } catch (TooManyRequestsException e) {
      FormLimits.reject(e, errors, response);
      return VIEW;
    }
    return "redirect:/forgot-password/sent";
  }

  @GetMapping("/forgot-password/sent")
  String sent() {
    return "account/forgot-password-sent";
  }
}
