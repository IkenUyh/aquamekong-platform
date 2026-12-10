package com.aquamekong.controller;

import com.aquamekong.controller.field.SowingCalendarController;
import com.aquamekong.dto.field.SowingDtos.Climatology;
import com.aquamekong.dto.field.SowingDtos.SowingCalendar;
import com.aquamekong.security.JsonAuthErrorHandler;
import com.aquamekong.security.JwtService;
import com.aquamekong.security.SecurityConfig;
import com.aquamekong.service.field.SowingCalendarService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lịch gieo mở cho khách kể cả khi tắt PUBLIC_READ_ENABLED, như tra nhanh và hồ sơ ruộng */
@WebMvcTest(SowingCalendarController.class)
@Import({SecurityConfig.class, JwtService.class, JsonAuthErrorHandler.class})
@TestPropertySource(properties = "app.security.public-read=false")
class SowingCalendarControllerTest {

    @Autowired MockMvc mvc;
    @MockBean SowingCalendarService sowingService;
    @MockBean UserDetailsService userDetailsService;

    private static SowingCalendar calendar() {
        return new SowingCalendar("NONE_EXCEEDED", 3L, "Phú Hữu", "lua", 95, "Làm đòng – trổ", 4.0,
                List.of(2022, 2023, 2024), List.of(), List.of(), null);
    }

    @Test
    @WithAnonymousUser
    void guestsGetTheCalendarForAStationAndCrop() throws Exception {
        when(sowingService.calendar(3L, "lua", 95)).thenReturn(Optional.of(calendar()));
        mvc.perform(get("/api/v1/sowing-calendar").param("stationId", "3").param("cropCode", "lua").param("varietyDays", "95"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NONE_EXCEEDED"))
                .andExpect(jsonPath("$.seasons[0]").value(2022));
    }

    @Test
    @WithAnonymousUser
    void guestsGetTheCalendarOfAField() throws Exception {
        when(sowingService.forField(5L)).thenReturn(Optional.of(calendar()));
        mvc.perform(get("/api/v1/fields/5/sowing-calendar")).andExpect(status().isOk())
                .andExpect(jsonPath("$.stationName").value("Phú Hữu"));

        when(sowingService.forField(6L)).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/fields/6/sowing-calendar")).andExpect(status().isNoContent());
    }

    @Test
    @WithAnonymousUser
    void noContentForCropsWithoutStages() throws Exception {
        when(sowingService.calendar(3L, "dua", null)).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/sowing-calendar").param("stationId", "3").param("cropCode", "dua"))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithAnonymousUser
    void badInputIsAClientError() throws Exception {
        mvc.perform(get("/api/v1/sowing-calendar").param("cropCode", "lua")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/sowing-calendar").param("stationId", "3").param("cropCode", "lua").param("varietyDays", "x"))
                .andExpect(status().isBadRequest());
        verify(sowingService, never()).calendar(anyLong(), any(), any());

        when(sowingService.calendar(3L, "lua", 0)).thenThrow(new IllegalArgumentException("Số ngày của giống phải từ 1 tới 3650"));
        mvc.perform(get("/api/v1/sowing-calendar").param("stationId", "3").param("cropCode", "lua").param("varietyDays", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Số ngày của giống phải từ 1 tới 3650"));

        when(sowingService.calendar(99L, "lua", 95)).thenThrow(new EntityNotFoundException("Không tìm thấy trạm: 99"));
        mvc.perform(get("/api/v1/sowing-calendar").param("stationId", "99").param("cropCode", "lua").param("varietyDays", "95"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithAnonymousUser
    void onlyGetIsOpen() throws Exception {
        mvc.perform(post("/api/v1/sowing-calendar").param("stationId", "3").param("cropCode", "lua"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser
    void climatologyFollowsTheStationReadRule() throws Exception {
        when(sowingService.climatology(3L)).thenReturn(new Climatology(3L, "Phú Hữu", List.of(), 0, List.of(), null, null));
        mvc.perform(get("/api/v1/stations/3/salinity-climatology")).andExpect(status().isOk())
                .andExpect(jsonPath("$.seasonsAvailable").value(0));
    }

    @Test
    @WithAnonymousUser
    void climatologyIsNotOpenToGuestsWhenPublicReadIsOff() throws Exception {
        mvc.perform(get("/api/v1/stations/3/salinity-climatology")).andExpect(status().isUnauthorized());
    }
}
