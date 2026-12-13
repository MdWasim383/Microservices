package com.wasim.rating.controllers;

import com.wasim.rating.entities.Rating;
import com.wasim.rating.services.RatingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RatingController.class)
@AutoConfigureMockMvc(addFilters = false)
class RatingPaginationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private RatingService ratingService;

    @Test
    void acceptsPagingParametersAndReturnsMetadata() throws Exception {
        Rating rating = new Rating("rating-1", "user-1", "hotel-1", "5", "Great");
        when(ratingService.getRatings(any()))
                .thenReturn(new PageImpl<>(List.of(rating), PageRequest.of(1, 1), 3));

        mockMvc.perform(get("/ratings/paged")
                        .param("page", "1")
                        .param("size", "1")
                        .param("sort", "ratingId,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].rating").value("5"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(3));

        verify(ratingService).getRatings(argThat(pageable ->
                pageable.getPageNumber() == 1
                        && pageable.getPageSize() == 1
                        && pageable.getSort().getOrderFor("ratingId").isDescending()));
    }
}
