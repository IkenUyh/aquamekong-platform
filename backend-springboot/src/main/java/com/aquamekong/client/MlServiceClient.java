package com.aquamekong.client;

import com.aquamekong.exception.InsufficientDataException;
import com.aquamekong.exception.MlServiceException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * HTTP client gọi sang ML service (FastAPI) — POST /api/v1/predict.
 */
@Slf4j
@Component
public class MlServiceClient {

    private final RestClient restClient;

    public MlServiceClient(@Qualifier("mlRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    /** Điểm đánh giá ST-GNN đã cài (GET /api/v1/models/stgnn); rỗng nếu chưa cài. */
    public Optional<Map<String, Object>> stgnnModelInfo() {
        try {
            Map<String, Object> body = restClient.get()
                    .uri("/api/v1/models/stgnn")
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            return Optional.ofNullable(body);
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            log.error("Gọi ML service lấy thông tin ST-GNN thất bại: {}", e.getMessage());
            throw new MlServiceException("Không gọi được ML service: " + e.getMessage(), e);
        }
    }

    /** Backtest độ chính xác của mô hình dự báo (GET /api/v1/evaluation/accuracy), JSON chuyển thẳng cho frontend */
    public Map<String, Object> accuracy(int days) {
        try {
            return restClient.get()
                    .uri(uri -> uri.path("/api/v1/evaluation/accuracy").queryParam("days", days).build())
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
        } catch (RestClientException e) {
            log.error("Gọi ML service lấy độ chính xác dự báo thất bại: {}", e.getMessage());
            throw new MlServiceException("Không gọi được ML service: " + e.getMessage(), e);
        }
    }

    /**
     * Điểm cảnh báo sớm trên từng mùa khô cũ (GET /api/v1/evaluation/early-warning), JSON chuyển thẳng cho frontend;
     * rỗng khi mô hình rủi ro chưa học xong lần đầu.
     */
    public Optional<Map<String, Object>> earlyWarning() {
        try {
            return Optional.ofNullable(restClient.get()
                    .uri("/api/v1/evaluation/early-warning")
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {}));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            log.error("Gọi ML service lấy điểm cảnh báo sớm thất bại: {}", e.getMessage());
            throw new MlServiceException("Không gọi được ML service: " + e.getMessage(), e);
        }
    }

    /**
     * Cảnh báo sớm lẽ ra đã gửi trong [from, to] (chạy lại mô hình rủi ro trên mùa khô cũ), mỗi trạm theo ngưỡng của nó.
     * Lỗi thì ném MlServiceException: trang Phát lại vẫn chạy được, chỉ không có cảnh báo sớm.
     */
    public EarlyWarningEpisodes earlyWarningEpisodes(LocalDate from, LocalDate to, Map<Long, Double> thresholds) {
        String param = thresholds.entrySet().stream()
                .map(e -> e.getKey() + ":" + e.getValue())
                .collect(Collectors.joining(","));
        try {
            EarlyWarningEpisodes body = restClient.get()
                    .uri(uri -> uri.path("/api/v1/evaluation/early-warning/episodes")
                            .queryParam("from", from).queryParam("to", to).queryParam("thresholds", param).build())
                    .retrieve()
                    .body(EarlyWarningEpisodes.class);
            if (body == null) {
                throw new MlServiceException("ML service trả về dữ liệu rỗng cho cảnh báo sớm");
            }
            return body;
        } catch (RestClientException e) {
            log.error("Gọi ML service lấy cảnh báo sớm cho Phát lại thất bại: {}", e.getMessage());
            throw new MlServiceException("Không gọi được ML service: " + e.getMessage(), e);
        }
    }

    /**
     * Dự báo của một trạm chạy lại trên mùa khô (mô hình của mùa chỉ học số đo trước mùa đó), cho các ngày dự báo
     * trong [from, to]. Lỗi thì ném MlServiceException.
     */
    public EarlyWarningRerun earlyWarningRerun(Long stationId, LocalDate from, LocalDate to) {
        try {
            EarlyWarningRerun body = restClient.get()
                    .uri(uri -> uri.path("/api/v1/evaluation/early-warning/rerun")
                            .queryParam("station_id", stationId).queryParam("from", from).queryParam("to", to).build())
                    .retrieve()
                    .body(EarlyWarningRerun.class);
            if (body == null) {
                throw new MlServiceException("ML service trả về dữ liệu rỗng cho dự báo chạy lại");
            }
            return body;
        } catch (RestClientException e) {
            log.error("Gọi ML service lấy dự báo chạy lại của trạm {} thất bại: {}", stationId, e.getMessage());
            throw new MlServiceException("Không gọi được ML service: " + e.getMessage(), e);
        }
    }

    public PredictionResponse predict(Long stationId, int daysAhead) {
        try {
            PredictionResponse response = restClient.post()
                    .uri("/api/v1/predict")
                    .body(new PredictionRequest(stationId, daysAhead))
                    .retrieve()
                    .body(PredictionResponse.class);
            if (response == null || response.predictions() == null) {
                throw new MlServiceException("ML service trả về dữ liệu rỗng cho trạm " + stationId);
            }
            return response;
        } catch (HttpClientErrorException.UnprocessableEntity e) {
            // ml-service trả 422 + detail dạng chuỗi khi trạm không đủ số đo; 422 của FastAPI khi request sai định
            // dạng thì detail là danh sách lỗi, đó vẫn là lỗi thật
            Map<?, ?> body = e.getResponseBodyAs(Map.class);
            if (body != null && body.get("detail") instanceof String detail) {
                log.info("ML service không dự báo trạm {}: {}", stationId, detail);
                throw new InsufficientDataException(detail, e);
            }
            log.error("Gọi ML service thất bại cho trạm {}: {}", stationId, e.getMessage());
            throw new MlServiceException("Không gọi được ML service: " + e.getMessage(), e);
        } catch (RestClientException e) {
            log.error("Gọi ML service thất bại cho trạm {}: {}", stationId, e.getMessage());
            throw new MlServiceException("Không gọi được ML service: " + e.getMessage(), e);
        }
    }

    public record PredictionRequest(
            @JsonProperty("station_id") Long stationId,
            @JsonProperty("days_ahead") int daysAhead) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PredictionResponse(
            @JsonProperty("station_id") Long stationId,
            List<PredictionItem> predictions,
            @JsonProperty("model_version") String modelVersion,
            // Ngày cuối có dữ liệu đầu vào (chỉ ST-GNN gửi)
            @JsonProperty("data_end") LocalDate dataEnd) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PredictionItem(
            LocalDate date,
            Double salinity,
            Double confidence,
            @JsonProperty("lower_bound") Double lowerBound,
            @JsonProperty("upper_bound") Double upperBound,
            @JsonProperty("risk_salinity") Double riskSalinity,
            @JsonProperty("model_version") String modelVersion) {
    }

    /**
     * available: đã có kết quả chạy lại mùa khô; seasons: các mùa khô giao với khoảng ngày (chỉ trong đó mới có cảnh báo sớm);
     * stations: id trạm -> cảnh báo sớm.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EarlyWarningEpisodes(boolean available, List<Season> seasons, Map<Long, List<Episode>> stations) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EarlyWarningRerun(boolean available, String modelVersion, List<RerunSeason> seasons,
                                    List<RerunPoint> points) {
    }

    /** trainedUntil: ngày cuối của số đo mô hình mùa đó được học */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RerunSeason(String label, LocalDate from, LocalDate to, LocalDate trainedUntil) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RerunPoint(LocalDate issuedOn, LocalDate forecastDate, int leadDays, double predicted) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Season(String label, LocalDate from, LocalDate to) {
    }

    /**
     * start: sáng app báo; end: sáng số đo xác nhận đã vượt (HIT) hoặc sáng báo hết nguy cơ (MISS), null = chưa rõ (OPEN);
     * firstRiskDate: ngày đầu tiên có thể vượt; peak: mức có thể lên tới cao nhất lúc báo.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Episode(LocalDate start, LocalDate end, String outcome, LocalDate firstRiskDate, Double peak) {
    }
}
