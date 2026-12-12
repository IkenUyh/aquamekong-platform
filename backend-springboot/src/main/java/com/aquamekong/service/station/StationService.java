package com.aquamekong.service.station;

import com.aquamekong.dto.GeoJsonResponse;
import com.aquamekong.dto.station.StationDto;
import com.aquamekong.entity.enums.StationStatus;
import com.aquamekong.entity.station.River;
import com.aquamekong.entity.station.Station;
import com.aquamekong.entity.telemetry.Measurement;
import com.aquamekong.repository.station.RiverRepository;
import com.aquamekong.repository.station.StationRepository;
import com.aquamekong.repository.telemetry.MeasurementRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StationService {

    /** Số đo của một chỉ số cũ hơn số đo mới nhất của trạm quá mốc này thì coi là chỉ số đã ngừng đo */
    static final Duration STALE_METRIC_AGE = Duration.ofDays(3);

    private final StationRepository stationRepository;
    private final RiverRepository riverRepository;
    private final MeasurementRepository measurementRepository;
    private final GeometryFactory geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);

    /**
     * Lấy tất cả trạm kèm metrics mới nhất.
     */
    @Transactional(readOnly = true)
    public List<StationDto> getAllStations() {
        List<Station> stations = stationRepository.findAll();
        List<Measurement> latestMeasurements = measurementRepository.findLatestMeasurementPerStation();

        Map<Long, List<Measurement>> measurementMap = latestMeasurements.stream()
                .collect(Collectors.groupingBy(m -> m.getStation().getId()));

        return stations.stream()
                .map(s -> toDto(s, measurementMap.get(s.getId())))
                .collect(Collectors.toList());
    }

    /**
     * Lấy tất cả trạm dưới dạng GeoJSON FeatureCollection.
     */
    @Transactional(readOnly = true)
    public GeoJsonResponse getAllStationsAsGeoJson() {
        List<StationDto> stations = getAllStations();

        List<GeoJsonResponse.Feature> features = stations.stream()
                .map(this::toGeoJsonFeature)
                .collect(Collectors.toList());

        return GeoJsonResponse.builder()
                .type("FeatureCollection")
                .features(features)
                .build();
    }

    /**
     * Lấy chi tiết 1 trạm.
     */
    @Transactional(readOnly = true)
    public StationDto getStationById(Long id) {
        Station station = stationRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Station not found: " + id));
        List<Measurement> measurements = measurementRepository.findLatestPerMetricByStationId(id);
        return toDto(station, measurements);
    }

    /**
     * Tạo trạm mới.
     */
    @Transactional
    public StationDto createStation(StationDto dto) {
        // Các cột NOT NULL của bảng stations: báo lỗi 400 rõ ràng thay vì NPE / lỗi ràng buộc DB
        if (dto.getCode() == null || dto.getCode().isBlank()) throw new IllegalArgumentException("Chưa nhập mã trạm");
        if (dto.getName() == null || dto.getName().isBlank()) throw new IllegalArgumentException("Chưa nhập tên trạm");
        if (dto.getRiverId() == null) throw new IllegalArgumentException("Chưa chọn sông");
        validateCoordinates(dto.getLongitude(), dto.getLatitude());
        if (stationRepository.findByCode(dto.getCode().trim()).isPresent()) {
            throw new IllegalArgumentException("Mã trạm đã tồn tại: " + dto.getCode());
        }
        River river = riverRepository.findById(dto.getRiverId())
                .orElseThrow(() -> new EntityNotFoundException("River not found: " + dto.getRiverId()));

        Station station = Station.builder()
                .code(dto.getCode().trim())
                .name(dto.getName().trim())
                .river(river)
                .location(geometryFactory.createPoint(
                        new Coordinate(dto.getLongitude(), dto.getLatitude())))
                .province(dto.getProvince())
                .status(dto.getStatus() != null ? dto.getStatus() : StationStatus.ACTIVE)
                .build();

        Station saved = stationRepository.save(station);
        return toDto(saved, Collections.emptyList());
    }

    /**
     * Cập nhật trạm.
     */
    @Transactional
    public StationDto updateStation(Long id, StationDto dto) {
        Station station = stationRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Station not found: " + id));

        if (dto.getRiverId() != null) {
            River river = riverRepository.findById(dto.getRiverId())
                    .orElseThrow(() -> new EntityNotFoundException("River not found: " + dto.getRiverId()));
            station.setRiver(river);
        }
        if (dto.getName() != null) station.setName(dto.getName());
        if (dto.getProvince() != null) station.setProvince(dto.getProvince());
        if (dto.getStatus() != null) station.setStatus(dto.getStatus());
        if (dto.getLongitude() != null || dto.getLatitude() != null) {
            validateCoordinates(dto.getLongitude(), dto.getLatitude());
            station.setLocation(geometryFactory.createPoint(
                    new Coordinate(dto.getLongitude(), dto.getLatitude())));
        }

        Station saved = stationRepository.save(station);
        List<Measurement> measurements = measurementRepository.findLatestPerMetricByStationId(id);
        return toDto(saved, measurements);
    }

    /**
     * Xóa trạm.
     */
    @Transactional
    public void deleteStation(Long id) {
        if (!stationRepository.existsById(id)) {
            throw new EntityNotFoundException("Station not found: " + id);
        }
        stationRepository.deleteById(id);
    }

    /**
     * Tìm trạm trong bán kính (km).
     */
    @Transactional(readOnly = true)
    public GeoJsonResponse findNearbyStations(double lng, double lat, double radiusKm) {
        double radiusMeters = radiusKm * 1000;
        List<Station> stations = stationRepository.findNearbyStations(lng, lat, radiusMeters);

        List<Measurement> latestMeasurements = measurementRepository.findLatestMeasurementPerStation();
        Map<Long, List<Measurement>> measurementMap = latestMeasurements.stream()
                .collect(Collectors.groupingBy(m -> m.getStation().getId()));

        List<GeoJsonResponse.Feature> features = stations.stream()
                .map(s -> toGeoJsonFeature(toDto(s, measurementMap.get(s.getId()))))
                .collect(Collectors.toList());

        return GeoJsonResponse.builder()
                .type("FeatureCollection")
                .features(features)
                .build();
    }

    // ===== Helpers =====

    private static void validateCoordinates(Double longitude, Double latitude) {
        if (longitude == null || latitude == null) throw new IllegalArgumentException("Chưa nhập đủ kinh độ / vĩ độ");
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new IllegalArgumentException("Toạ độ không hợp lệ");
        }
    }

    private StationDto toDto(Station station, List<Measurement> measurements) {
        StationDto.StationDtoBuilder builder = StationDto.builder()
                .id(station.getId())
                .riverId(station.getRiver() != null ? station.getRiver().getId() : null)
                .riverName(station.getRiver() != null ? station.getRiver().getName() : null)
                .code(station.getCode())
                .name(station.getName())
                .longitude(station.getLocation().getX())
                .latitude(station.getLocation().getY())
                .province(station.getProvince())
                .status(station.getStatus() != null ? station.getStatus() : StationStatus.ACTIVE)
                .createdAt(station.getCreatedAt())
                .updatedAt(station.getUpdatedAt());

        if (measurements != null && !measurements.isEmpty()) {
            OffsetDateTime newest = measurements.stream()
                    .map(Measurement::getRecordedAt)
                    .max(Comparator.naturalOrder())
                    .orElseThrow();
            builder.lastMeasuredAt(newest);
            measurements = currentMeasurements(measurements);
            builder.metricTypes(measurements.stream().map(Measurement::getMetricType).distinct().sorted().toList());
            for (Measurement m : measurements) {
                if ("SALINITY".equalsIgnoreCase(m.getMetricType())) {
                    builder.latestSalinity(m.getValue());
                    builder.salinityLevel(classifySalinity(m.getValue()));
                } else if ("WATER_LEVEL".equalsIgnoreCase(m.getMetricType())) {
                    builder.latestWaterLevel(m.getValue());
                } else if ("FLOW_RATE".equalsIgnoreCase(m.getMetricType())) {
                    builder.latestFlowRate(m.getValue());
                }
            }
        }

        return builder.build();
    }

    private GeoJsonResponse.Feature toGeoJsonFeature(StationDto dto) {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("id", dto.getId());
        properties.put("riverId", dto.getRiverId());
        properties.put("riverName", dto.getRiverName());
        properties.put("code", dto.getCode());
        properties.put("name", dto.getName());
        properties.put("province", dto.getProvince());
        properties.put("status", dto.getStatus() != null ? dto.getStatus().name() : "ACTIVE");
        properties.put("latestSalinity", dto.getLatestSalinity());
        properties.put("latestWaterLevel", dto.getLatestWaterLevel());
        properties.put("latestFlowRate", dto.getLatestFlowRate());
        properties.put("salinityLevel", dto.getSalinityLevel());
        properties.put("lastMeasuredAt", dto.getLastMeasuredAt());
        properties.put("metricTypes", dto.getMetricTypes());
        properties.put("updatedAt", dto.getUpdatedAt());

        return GeoJsonResponse.Feature.builder()
                .type("Feature")
                .geometry(GeoJsonResponse.Geometry.builder()
                        .type("Point")
                        .coordinates(new double[]{dto.getLongitude(), dto.getLatitude()})
                        .build())
                .properties(properties)
                .build();
    }

    /**
     * Số đo mới nhất (mỗi chỉ số một dòng) của MỘT trạm, bỏ chỉ số đã ngừng đo: cũ hơn số đo mới nhất của trạm quá
     * STALE_METRIC_AGE (vd. lưu lượng chỉ có trong bộ dữ liệu cũ, RYNAN không đo). Báo cáo dùng chung quy tắc này,
     * để một trạm hiện "—" ở danh sách trạm không bị đếm vào mức mặn nào.
     */
    public static List<Measurement> currentMeasurements(List<Measurement> latestOfStation) {
        if (latestOfStation == null || latestOfStation.isEmpty()) return List.of();
        OffsetDateTime newest = latestOfStation.stream()
                .map(Measurement::getRecordedAt)
                .max(Comparator.naturalOrder())
                .orElseThrow();
        return latestOfStation.stream()
                .filter(m -> !m.getRecordedAt().isBefore(newest.minus(STALE_METRIC_AGE)))
                .toList();
    }

    public static String classifySalinity(Double salinity) {
        if (salinity == null) return "UNKNOWN";
        if (salinity < 1.0) return "LOW";
        if (salinity <= 4.0) return "MEDIUM";
        return "HIGH";
    }
}
