package com.aquamekong.controller.partner;

import com.aquamekong.dto.partner.PartnerDtos.*;
import com.aquamekong.entity.partner.PartnerApiKey.Plan;
import com.aquamekong.security.JsonAuthErrorHandler;
import com.aquamekong.security.JwtService;
import com.aquamekong.security.PartnerApiKeyAuthenticationFilter;
import com.aquamekong.security.SecurityConfig;
import com.aquamekong.service.partner.PartnerAdminService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({PartnerAdminController.class, DeveloperConfigController.class})
@Import({SecurityConfig.class, JwtService.class, JsonAuthErrorHandler.class, PartnerApiKeyAuthenticationFilter.class})
@TestPropertySource(properties = "app.security.public-read=false")
class PartnerAdminControllerTest {

    @Autowired MockMvc mvc;
    @MockBean PartnerAdminService adminService;
    @MockBean UserDetailsService userDetailsService;

    @Test
    @WithAnonymousUser
    void developerConfigStaysPublicEvenWhenPrivateReadEnabled() throws Exception {
        when(adminService.developerConfig()).thenReturn(new DeveloperConfigDto(
                false, 90, List.of(new PlanInfoDto(Plan.FREE, "Miễn phí", 30, 1000))));

        mvc.perform(get("/api/v1/developers/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rawMeasurementsEnabled").value(false))
                .andExpect(jsonPath("$.maxExportDays").value(90));
    }

    @Test
    @WithMockUser(roles = "OPERATOR")
    void operatorCannotManagePartnerKeys() throws Exception {
        mvc.perform(get("/api/v1/admin/partner-keys")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/admin/partner-keys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"HTX A\",\"plan\":\"FREE\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void adminCanCreateAndRevokePartnerKey() throws Exception {
        PartnerKeyDto dto = new PartnerKeyDto(1L, "HTX A", "tech@htx.vn", Plan.PRO, "amk_123456789012",
                120, 20000, true, null, null, null, "admin", OffsetDateTime.now(), 0, 0, 0, 0);
        when(adminService.createKey(any(), eq("admin"))).thenReturn(new CreateKeyResponse(dto, "amk_123456789012_secret"));

        mvc.perform(post("/api/v1/admin/partner-keys")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"HTX A\",\"contactEmail\":\"tech@htx.vn\",\"plan\":\"PRO\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.apiKey").value("amk_123456789012_secret"))
                .andExpect(jsonPath("$.key.keyPrefix").value("amk_123456789012"));

        when(adminService.revokeKey(1L)).thenReturn(dto);
        mvc.perform(post("/api/v1/admin/partner-keys/1/revoke"))
                .andExpect(status().isOk());
        verify(adminService).revokeKey(1L);
    }
}

