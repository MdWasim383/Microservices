package com.wasim.hotel.controllers;

import com.wasim.hotel.entites.Hotel;
import com.wasim.hotel.services.HotelService;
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

@WebMvcTest(HotelController.class)
@AutoConfigureMockMvc(addFilters = false)
class HotelPaginationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private HotelService hotelService;

    @Test
    void acceptsPagingParametersAndReturnsMetadata() throws Exception {
        Hotel hotel = new Hotel("hotel-1", "Harbor", "North", "About");
        when(hotelService.getHotels(any()))
                .thenReturn(new PageImpl<>(List.of(hotel), PageRequest.of(1, 1), 3));

        mockMvc.perform(get("/hotels/paged")
                        .param("page", "1")
                        .param("size", "1")
                        .param("sort", "name,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Harbor"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(3));

        verify(hotelService).getHotels(argThat(pageable ->
                pageable.getPageNumber() == 1
                        && pageable.getPageSize() == 1
                        && pageable.getSort().getOrderFor("name").isDescending()));
    }
}
