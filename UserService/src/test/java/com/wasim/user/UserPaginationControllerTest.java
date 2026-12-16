package com.wasim.user;

import com.wasim.user.controllers.UserController;
import com.wasim.user.entities.User;
import com.wasim.user.services.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
@AutoConfigureMockMvc(addFilters = false)
class UserPaginationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private UserService userService;

    @Test
    void acceptsPagingParametersAndReturnsMetadata() throws Exception {
        User user = User.builder().userId("user-1").name("Alice").build();
        when(userService.getUsers(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageImpl<>(List.of(user), PageRequest.of(1, 1), 3));

        mockMvc.perform(get("/users/paged")
                        .param("page", "1")
                        .param("size", "1")
                        .param("sort", "name,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Alice"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(3));

        verify(userService).getUsers(argThat(pageable ->
                pageable.getPageNumber() == 1
                        && pageable.getPageSize() == 1
                        && pageable.getSort().getOrderFor("name").isDescending()));
    }

    @Test
    void exposesOnlyDisplayNameForPublicRatingAttribution() throws Exception {
        when(userService.getProfile("user-1"))
                .thenReturn(User.builder().userId("user-1").name("Alice").email("alice@example.com").build());

        mockMvc.perform(get("/users/user-1/display-name"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("user-1"))
                .andExpect(jsonPath("$.name").value("Alice"))
                .andExpect(jsonPath("$.email").doesNotExist());
    }
}
