package com.mii.blog.web;

import com.mii.blog.security.AccountPrincipal;
import com.mii.blog.user.Profile;
import com.mii.blog.user.ProfileService;
import com.mii.blog.user.UpdateProfileRequest;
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
class ProfilePageController {

  private static final String VIEW = "account/profile";

  private final ProfileService profiles;

  ProfilePageController(ProfileService profiles) {
    this.profiles = profiles;
  }

  @GetMapping("/profile")
  String show(@AuthenticationPrincipal AccountPrincipal account, Model model) {
    Profile profile = profiles.find(account.getId());
    model.addAttribute("profile", profile);
    model.addAttribute(
        "profileForm", new UpdateProfileRequest(profile.displayName(), profile.bio()));
    return VIEW;
  }

  @PostMapping("/profile")
  String save(
      @AuthenticationPrincipal AccountPrincipal account,
      @Valid @ModelAttribute("profileForm") UpdateProfileRequest form,
      BindingResult errors,
      Model model,
      RedirectAttributes redirect) {
    if (errors.hasErrors()) {
      model.addAttribute("profile", profiles.find(account.getId()));
      return VIEW;
    }
    profiles.update(account.getId(), form);
    redirect.addFlashAttribute("successMessage", "Profile saved.");
    return "redirect:/profile";
  }
}
