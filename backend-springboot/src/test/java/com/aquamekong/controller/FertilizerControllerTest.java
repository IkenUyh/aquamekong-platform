package com.aquamekong.controller;

import com.aquamekong.controller.field.FertilizerController;
import com.aquamekong.dto.field.FertilizerDtos.FertilizerDto;
import com.aquamekong.dto.field.FertilizerDtos.FieldFertilizerPlanDto;
import com.aquamekong.dto.field.FertilizerDtos.ScheduleItemDto;
import com.aquamekong.security.JsonAuthErrorHandler;
import com.aquamekong.security.JwtService;
import com.aquamekong.security.SecurityConfig;
import com.aquamekong.service.field.FieldFertilizerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(FertilizerController.class)
@Import({SecurityConfig.class, JwtService.class, JsonAuthErrorHandler.class})
class FertilizerControllerTest {

    @Autowired MockMvc mvc;
    @MockBean FieldFertilizerService fertilizerService;
    @MockBean UserDetailsService userDetailsService;

    @Test
    @WithAnonymousUser
    void catalogAndFieldPlanArePubliclyAccessible() throws Exception {
        when(fertilizerService.listCatalog()).thenReturn(List.of(new FertilizerDto(
                "kcl", "KCl (Kali clorua)", "PRIMARY", 0.0, 0.0, 60.0, 0.0, "QCVN",
                true, 116.3, "Rader 1943", 10000.0, "Tây Nam Bộ", LocalDate.of(2026, 12, 4), null)));
        when(fertilizerService.plan(4L)).thenReturn(Optional.of(new FieldFertilizerPlanDto(
                List.of(), List.of(), null, Map.of(), null, "Đây là gợi ý điều chỉnh dựa trên mặn nước sông, không thay cho phân tích đất.")));
        when(fertilizerService.plan(5L)).thenReturn(Optional.empty());

        mvc.perform(get("/api/v1/fertilizers")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("kcl"))
                .andExpect(jsonPath("$[0].hasChloride").value(true));
        mvc.perform(get("/api/v1/fields/4/fertilizer-plan")).andExpect(status().isOk())
                .andExpect(jsonPath("$.disclaimer").exists());
        mvc.perform(get("/api/v1/fields/5/fertilizer-plan")).andExpect(status().isNoContent());
    }

    @Test
    @WithAnonymousUser
    void scheduleAndPriceEndpointsValidateAndDelegate() throws Exception {
        ScheduleItemDto created = new ScheduleItemDto(
                10L, LocalDate.of(2026, 11, 16), "kcl", "KCl (Kali clorua)", "PRIMARY",
                50.0, 50.0, true, false, true, LocalDate.of(2026, 11, 20), "Mặn",
                true, "k2so4", "K₂SO₄ (Kali sunfat)", 60.0, 60.0, null, null,
                500_000L, 1_896_000L, 1_396_000L);
        when(fertilizerService.addSchedule(eq(4L), any())).thenReturn(created);

        mvc.perform(post("/api/v1/fields/4/fertilizer-schedules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"plannedOn":"2026-11-16","fertilizerCode":"kcl","amountKg":50}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.adjustedFertilizerCode").value("k2so4"));

        mvc.perform(post("/api/v1/fields/4/fertilizer-schedules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"plannedOn":"2026-11-16","fertilizerCode":"kcl","amountKg":0}"""))
                .andExpect(status().isBadRequest());

        mvc.perform(put("/api/v1/fields/4/fertilizer-prices/kcl")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"priceVndKg":15000}"""))
                .andExpect(status().isNoContent());
        verify(fertilizerService).setPrice(eq(4L), eq("kcl"), any());

        mvc.perform(delete("/api/v1/fields/4/fertilizer-prices/kcl")).andExpect(status().isNoContent());
        verify(fertilizerService).resetPrice(4L, "kcl");
    }
}
