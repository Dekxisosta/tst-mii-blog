package com.mii.blog.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class HomePageTest extends PostgresTest {

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private PasswordEncoder passwords;

  @Test
  void sendsVisitorsToTheLoginPage() throws Exception {
    mvc.perform(get("/")).andExpect(redirectedUrl("/login"));
  }

  @Test
  void sendsSignedInUsersToTheirProfile() throws Exception {
    User user =
        new User("home_user", "home@example.com", passwords.encode("correct horse battery"));
    user.setEmailVerified(true);
    users.saveAndFlush(user);
    MockHttpSession session =
        (MockHttpSession)
            mvc.perform(
                    post("/login")
                        .param("login", "home_user")
                        .param("password", "correct horse battery")
                        .with(csrf()))
                .andReturn()
                .getRequest()
                .getSession(false);

    mvc.perform(get("/").session(session)).andExpect(redirectedUrl("/profile"));
  }
}
