package com.mii.blog.common.error;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

class ApiExceptionHandlerTest {

  private final MockMvc mvc =
      MockMvcBuilders.standaloneSetup(new FailingController())
          .setControllerAdvice(new ApiExceptionHandler())
          .build();

  @Test
  void mapsDomainErrors() throws Exception {
    mvc.perform(get("/conflict"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:name-taken"))
        .andExpect(jsonPath("$.detail").value("Taken."));
  }

  @Test
  void listsFieldErrors() throws Exception {
    mvc.perform(post("/body").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:validation"))
        .andExpect(jsonPath("$.errors[0].field").value("name"));
  }

  @Test
  void hidesTheCauseOfUnexpectedErrors() throws Exception {
    mvc.perform(get("/crash"))
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.detail").value("Something went wrong on our side."));
  }

  record Body(@NotBlank String name) {}

  static class NameTakenException extends DomainException {
    NameTakenException() {
      super(HttpStatus.CONFLICT, "name-taken", "Taken.");
    }
  }

  @RestController
  static class FailingController {
    @GetMapping("/conflict")
    void conflict() {
      throw new NameTakenException();
    }

    @GetMapping("/crash")
    void crash() {
      throw new IllegalStateException("secret");
    }

    @PostMapping("/body")
    void body(@Valid @RequestBody Body body) {}
  }
}
