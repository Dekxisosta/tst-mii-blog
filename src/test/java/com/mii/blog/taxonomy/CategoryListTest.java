package com.mii.blog.taxonomy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CategoryListTest extends PostgresTest {

  @Autowired private MockMvc mvc;
  @Autowired private CategoryRepository categories;
  @Autowired private CategoryService service;

  @Test
  void anyoneSeesTheSeededCategory() throws Exception {
    mvc.perform(get("/api/v1/categories"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[?(@.slug == 'uncategorized')].name").value("Uncategorized"))
        .andExpect(jsonPath("$[0].id").isNotEmpty())
        .andExpect(jsonPath("$[0].createdAt").doesNotExist());
  }

  @Test
  void sortsByNameWhateverTheCase() {
    categories.saveAndFlush(new Category("zz list b", "zz-list-b", null));
    categories.saveAndFlush(new Category("ZZ list c", "zz-list-c", null));
    categories.saveAndFlush(new Category("ZZ list a", "zz-list-a", "First"));

    List<String> slugs =
        service.list().stream()
            .map(CategoryResponse::slug)
            .filter(slug -> slug.startsWith("zz-list-"))
            .toList();

    assertThat(slugs).containsExactly("zz-list-a", "zz-list-b", "zz-list-c");
  }
}
