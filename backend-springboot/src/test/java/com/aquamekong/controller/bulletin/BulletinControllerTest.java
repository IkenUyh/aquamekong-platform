package com.aquamekong.controller.bulletin;

import com.aquamekong.dto.bulletin.BulletinDtos.BulletinDto;
import com.aquamekong.dto.bulletin.BulletinDtos.BulletinSummary;
import com.aquamekong.dto.bulletin.BulletinDtos.ShareCreatedDto;
import com.aquamekong.dto.bulletin.BulletinDtos.ShareStatusDto;
import com.aquamekong.security.JsonAuthErrorHandler;
import com.aquamekong.security.JwtService;
import com.aquamekong.security.SecurityConfig;
import com.aquamekong.service.bulletin.BulletinService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Link chia sẻ công khai mở được ngay cả khi tắt PUBLIC_READ_ENABLED; quản lý bản tin chỉ dành cho chủ tài khoản */
@WebMvcTest(BulletinController.class)
@Import({SecurityConfig.class, JwtService.class, JsonAuthErrorHandler.class})
@TestPropertySource(properties = "app.security.public-read=false")
class BulletinControllerTest {

    @Autowired MockMvc mvc;
    @MockBean BulletinService bulletinService;
    @MockBean UserDetailsService userDetailsService;

    private static BulletinDto sampleBulletin() {
        return new BulletinDto(
                "Bản tin độ mặn 7 ngày",
                OffsetDateTime.of(2026, 3, 10, 8, 30, 0, 0, ZoneOffset.ofHours(7)),
                LocalDate.of(2026, 3, 10),
                LocalDate.of(2026, 3, 17),
                false,
                false,
                new BulletinSummary("GREEN", 0, 0, 0, 0, List.of()),
                List.of());
    }

    @Test
    @WithAnonymousUser
    void publicLinkWorksWithoutLoginEvenWhenPublicReadIsOff() throws Exception {
        when(bulletinService.getPublicBulletin("validToken1234567890")).thenReturn(sampleBulletin());

        mvc.perform(get("/api/v1/bulletin/public/validToken1234567890"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.title").value("Bản tin độ mặn 7 ngày"))
                .andExpect(jsonPath("$.showFieldNames").value(false));

        // Chỉ GET công khai
        mvc.perform(post("/api/v1/bulletin/public/validToken1234567890"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithAnonymousUser
    void revokedAndMissingPublicLinksReturn410And404() throws Exception {
        when(bulletinService.getPublicBulletin("revokedToken1234567890"))
                .thenThrow(new ResponseStatusException(HttpStatus.GONE, "Link bản tin này đã bị thu hồi."));
        when(bulletinService.getPublicBulletin("missingToken1234567890"))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bản tin."));

        mvc.perform(get("/api/v1/bulletin/public/revokedToken1234567890"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.message").value("Link bản tin này đã bị thu hồi."));

        mvc.perform(get("/api/v1/bulletin/public/missingToken1234567890"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithAnonymousUser
    void ownerEndpointsRequireAuthentication() throws Exception {
        mvc.perform(get("/api/v1/bulletin")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/bulletin/share")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/bulletin/share")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/bulletin/share")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "htx_a")
    void authenticatedUserCanReadBulletinAndManageShare() throws Exception {
        when(bulletinService.getMyBulletin("htx_a", true)).thenReturn(sampleBulletin());
        when(bulletinService.getShareStatus("htx_a")).thenReturn(new ShareStatusDto(false, null, null, false, null));
        when(bulletinService.createShare(eq("htx_a"), any())).thenReturn(
                new ShareCreatedDto(1L, "tok12345678901234567890", "HTX A", false, OffsetDateTime.now()));
        when(bulletinService.updateShare(eq("htx_a"), any())).thenReturn(
                new ShareStatusDto(true, 1L, "HTX A", true, OffsetDateTime.now()));

        mvc.perform(get("/api/v1/bulletin").param("showFieldNames", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Bản tin độ mặn 7 ngày"));

        mvc.perform(get("/api/v1/bulletin/share"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mvc.perform(post("/api/v1/bulletin/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"HTX A\",\"showFieldNames\":false}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value("tok12345678901234567890"));

        mvc.perform(patch("/api/v1/bulletin/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showFieldNames\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.showFieldNames").value(true));

        mvc.perform(delete("/api/v1/bulletin/share"))
                .andExpect(status().isNoContent());
        verify(bulletinService).revokeShare("htx_a");
    }
}
