package com.mii.blog.web;

import com.mii.blog.security.AccountPrincipal;
import com.mii.blog.security.RateLimit;
import com.mii.blog.security.RateLimiter;
import com.mii.blog.security.TooManyRequestsException;
import com.mii.blog.user.EmailTakenException;
import com.mii.blog.user.RegisterRequest;
import com.mii.blog.user.RegistrationService;
import com.mii.blog.user.UsernameTakenException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class RegistrationPageController {

  private static final String VIEW = "account/register";

  private final RegistrationService registration;
  private final RateLimiter limiter;

  RegistrationPageController(RegistrationService registration, RateLimiter limiter) {
    this.registration = registration;
    this.limiter = limiter;
  }

  @GetMapping("/register")
  String form(@AuthenticationPrincipal AccountPrincipal account, Model model) {
    if (account != null) {
      return "redirect:/profile";
    }
    model.addAttribute("registerForm", new RegisterRequest("", "", ""));
    return VIEW;
  }

  @PostMapping("/register")
  String register(
      @Valid @ModelAttribute("registerForm") RegisterRequest form,
      BindingResult errors,
      RedirectAttributes redirect,
      HttpServletRequest request,
      HttpServletResponse response) {
    if (errors.hasErrors()) {
      return VIEW;
    }
    try {
      // After validation, as in the API, so that typing mistakes do not use up the limit.
      limiter.check(RateLimit.REGISTER, request);
      registration.register(form);
    } catch (TooManyRequestsException e) {
      FormLimits.reject(e, errors, response);
      return VIEW;
    } catch (UsernameTakenException e) {
      errors.rejectValue("username", e.getSlug(), e.getMessage());
      return VIEW;
    } catch (EmailTakenException e) {
      errors.rejectValue("email", e.getSlug(), e.getMessage());
      return VIEW;
    }
    // Flash, not a parameter: the address stays out of the URL and the logs.
    redirect.addFlashAttribute("email", form.email());
    return "redirect:/register/check-email";
  }

  @GetMapping("/register/check-email")
  String checkEmail() {
    return "account/check-email";
  }
}
