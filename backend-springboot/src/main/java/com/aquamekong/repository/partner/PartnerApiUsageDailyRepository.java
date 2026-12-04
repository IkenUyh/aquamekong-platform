package com.aquamekong.repository.partner;

import com.aquamekong.entity.partner.PartnerApiUsageDaily;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface PartnerApiUsageDailyRepository extends JpaRepository<PartnerApiUsageDaily, Long> {

    Optional<PartnerApiUsageDaily> findByApiKeyIdAndUsageDate(Long apiKeyId, LocalDate usageDate);

    List<PartnerApiUsageDaily> findByApiKeyIdAndUsageDateGreaterThanEqualOrderByUsageDateDesc(
            Long apiKeyId, LocalDate fromDate);

    @Query("""
            SELECT u.apiKey.id AS apiKeyId,
                   COALESCE(SUM(u.requestCount), 0) AS requestCount,
                   COALESCE(SUM(u.rateLimitedCount), 0) AS rateLimitedCount
            FROM PartnerApiUsageDaily u
            WHERE u.usageDate >= :fromDate
            GROUP BY u.apiKey.id
            """)
    List<KeyUsageSummary> sumUsageByKeySince(@Param("fromDate") LocalDate fromDate);

    List<PartnerApiUsageDaily> findByUsageDate(LocalDate usageDate);

    interface KeyUsageSummary {
        Long getApiKeyId();

        long getRequestCount();

        long getRateLimitedCount();
    }
}

