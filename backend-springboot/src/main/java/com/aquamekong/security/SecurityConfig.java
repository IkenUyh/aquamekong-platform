package com.aquamekong.security;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

/**
 * Phân quyền theo role có sẵn trong DB (ROLE_ADMIN, ROLE_OPERATOR, ROLE_USER):
 * - Chưa đăng nhập: xem dữ liệu quan trắc, dự báo, cảnh báo, báo cáo (nếu PUBLIC_READ_ENABLED)
 * - USER (tự đăng ký được): + chạy dự báo, xem thiết bị/cảm biến, rule cảnh báo, bật thông báo đẩy
 * - OPERATOR: + thêm/sửa/xoá trạm, thiết bị, rule cảnh báo, xử lý cảnh báo
 * - ADMIN: + quản lý người dùng và API đối tác
 * - DEVICE (X-API-Key): chỉ /measurements/ingest
 * - PARTNER (X-API-Key riêng): chỉ GET /api/partner/v1/**
 */
@Configuration
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final ApiKeyAuthenticationFilter apiKeyAuthenticationFilter;
    private final PartnerApiKeyAuthenticationFilter partnerApiKeyAuthenticationFilter;
    private final JsonAuthErrorHandler authErrorHandler;

    /** Dữ liệu công khai cho người chưa đăng nhập (chỉ GET). Rule cảnh báo, thiết bị, người dùng không nằm ở đây. */
    static final String[] PUBLIC_READ_PATHS = {
            "/api/v1/stations/**", "/api/v1/rivers/**",
            "/api/v1/measurements/**", "/api/v1/telemetry/**",
            "/api/v1/forecasts/**", "/api/v1/reports/**", "/api/v1/recommendations/**", "/api/v1/crops",
            "/api/v1/alerts", "/api/v1/alerts/station/**", "/api/v1/alerts/status/**",
    };

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   @Value("${app.security.public-read:true}") boolean publicRead) throws Exception {
        http
                // Token nằm ở header Authorization (không dùng cookie) nên không cần CSRF
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Header bảo mật của mọi response API do Spring gắn (mặc định X-Frame-Options DENY, nosniff); nginx không
                // gắn thêm cho /api nữa (frontend/nginx.conf), nên Referrer-Policy cũng đặt ở đây cho cùng chính sách với trang
                .headers(h -> h.referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .exceptionHandling(e -> e.authenticationEntryPoint(authErrorHandler).accessDeniedHandler(authErrorHandler))
                .authorizeHttpRequests(auth -> {
                    auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/", "/error", "/actuator/health", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/login", "/api/v1/auth/register", "/api/v1/auth/google", "/api/v1/auth/zalo",
                                "/api/v1/auth/passkeys/login/start", "/api/v1/auth/passkeys/login/finish").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/config").permitAll()
                        // Trang nhà phát triển đọc cấu hình công khai (cờ RYNAN, hạn mức ngày, gói API)
                        .requestMatchers(HttpMethod.GET, "/api/v1/developers/config").permitAll()
                        // API đối tác: role riêng ROLE_PARTNER, chỉ GET trên tiền tố riêng, không mở thêm đường nào của app
                        .requestMatchers(HttpMethod.GET, "/api/partner/v1/**").hasRole("PARTNER")
                        .requestMatchers("/api/partner/**").denyAll();
                    if (publicRead) {
                        auth.requestMatchers(HttpMethod.GET, PUBLIC_READ_PATHS).permitAll();
                    }
                    auth
                        .requestMatchers(HttpMethod.POST, "/api/v1/measurements/ingest").hasAnyRole("DEVICE", "OPERATOR", "ADMIN")
                        .requestMatchers("/api/v1/users/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/admin/partner-keys", "/api/v1/admin/partner-keys/**").hasRole("ADMIN")
                        // Xoá trạm xoá dây chuyền toàn bộ số đo & cảnh báo của trạm -> chỉ ADMIN
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/stations/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/auth/**").authenticated()
                        // Mọi tài khoản (kể cả tự đăng ký) bật/tắt thông báo đẩy cho thiết bị của mình
                        .requestMatchers("/api/v1/push/**").hasAnyRole("USER", "OPERATOR", "ADMIN")
                        // Mọi tài khoản tự chọn trạm theo dõi của mình
                        .requestMatchers("/api/v1/watches/**").hasAnyRole("USER", "OPERATOR", "ADMIN")
                        // Hồ sơ ruộng dùng chung: khách cũng xem, khai, sửa, xoá được (kể cả khi tắt PUBLIC_READ_ENABLED)
                        .requestMatchers("/api/v1/fields/**").permitAll()
                        // Bảng phân bón theo hoạt chất đi kèm trang Ruộng của tôi (kể cả khi tắt PUBLIC_READ_ENABLED)
                        .requestMatchers(HttpMethod.GET, "/api/v1/fertilizers").permitAll()
                        // Chế độ Nông dân tra nhanh theo trạm + cây, không lưu gì (kể cả khi tắt PUBLIC_READ_ENABLED)
                        .requestMatchers(HttpMethod.GET, "/api/v1/plan/quick").permitAll()
                        // Lịch xuống giống tra theo trạm + cây, cũng không lưu gì
                        .requestMatchers(HttpMethod.GET, "/api/v1/sowing-calendar").permitAll()
                        // Link chia sẻ bản tin HTX chỉ đọc, mở được không cần đăng nhập (kể cả khi tắt PUBLIC_READ_ENABLED)
                        .requestMatchers(HttpMethod.GET, "/api/v1/bulletin/public/*").permitAll()
                        // Chủ tài khoản xem bản tin HTX và quản lý link chia sẻ từ station_watches của mình
                        .requestMatchers("/api/v1/bulletin", "/api/v1/bulletin/**").hasAnyRole("USER", "OPERATOR", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/forecasts/predict").hasAnyRole("USER", "OPERATOR", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/**").hasAnyRole("USER", "OPERATOR", "ADMIN")
                        .requestMatchers("/api/**").hasAnyRole("OPERATOR", "ADMIN")
                        .anyRequest().denyAll();
                })
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(partnerApiKeyAuthenticationFilter, JwtAuthenticationFilter.class)
                .addFilterBefore(apiKeyAuthenticationFilter, JwtAuthenticationFilter.class);
        return http.build();
    }

    // Ba filter là @Component -> Spring Boot sẽ tự đăng ký thêm vào servlet chain; chỉ chạy trong security chain
    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration(JwtAuthenticationFilter filter) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<ApiKeyAuthenticationFilter> apiKeyFilterRegistration(ApiKeyAuthenticationFilter filter) {
        FilterRegistrationBean<ApiKeyAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<PartnerApiKeyAuthenticationFilter> partnerApiKeyFilterRegistration(PartnerApiKeyAuthenticationFilter filter) {
        FilterRegistrationBean<PartnerApiKeyAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(UserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }
}
