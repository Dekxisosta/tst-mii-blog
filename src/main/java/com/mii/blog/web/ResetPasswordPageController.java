package com.mii.blog.web;

import com.mii.blog.security.RateLimit;
import com.mii.blog.security.RateLimiter;
import com.mii.blog.security.TooManyRequestsException;
import com.mii.blog.user.InvalidTokenException;
import com.mii.blog.user.PasswordResetService;
import com.mii.blog.user.ResetPasswordRequest;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class ResetPasswordPageController {

  private static final String VIEW = "account/reset-password";

  private final PasswordResetService passwordReset;
  private final RateLimiter limiter;

  ResetPasswordPageController(PasswordResetService passwordReset, RateLimiter limiter) {
    this.passwordReset = passwordReset;
    this.limiter = limiter;
  }

  /** Only shows the form: mail scanners open links, and must not use the token up. */
  @GetMapping("/reset-password")
  String form(@RequestParam(defaultValue = "") String token, Model model) {
    if (token.isBlank()) {
      return invalidLink(model);
    }
    model.addAttribute("resetPasswordForm", new ResetPasswordRequest(token, ""));
    return VIEW;
  }

  @PostMapping("/reset-password")
  String reset(
      @Valid @ModelAttribute("resetPasswordForm") ResetPasswordRequest form,
      BindingResult errors,
      Model model,
      RedirectAttributes redirect,
      HttpServletRequest request,
      HttpServletResponse response)
      throws ServletException {
    // The token field is hidden, so a fault in it cannot be corrected on the form.
    if (errors.hasFieldErrors("token")) {
      return invalidLink(model);
    }
    if (errors.hasErrors()) {
      return VIEW;
    }
    try {
      // After validation, as in the API, so that typing mistakes do not use up the limit.
      limiter.check(RateLimit.RESET_PASSWORD, request);
      passwordReset.reset(form.token(), form.password());
    } catch (TooManyRequestsException e) {
      FormLimits.reject(e, errors, response);
      return VIEW;
    } catch (InvalidTokenException e) {
      return invalidLink(model);
    }
    // Sign out here: a session ended on the next request would take the message with it.
    if (request.getUserPrincipal() != null) {
      request.logout();
    }
    redirect.addFlashAttribute(
        "successMessage", "Your password is changed. Log in with the new one.");
    return "redirect:/login";
  }

  private static String invalidLink(Model model) {
    model.addAttribute("invalidToken", true);
    return VIEW;
  }
}
