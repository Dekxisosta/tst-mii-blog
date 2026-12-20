package com.mii.blog.web;

import com.mii.blog.security.AccountPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Stands in until the public blog pages exist. */
@Controller
class HomePageController {

  @GetMapping("/")
  String home(@AuthenticationPrincipal AccountPrincipal account) {
    return account == null ? "redirect:/login" : "redirect:/profile";
  }
}
