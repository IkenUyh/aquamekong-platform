package com.aquamekong.repository.partner;

import com.aquamekong.entity.partner.PartnerWebhook;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface PartnerWebhookRepository extends JpaRepository<PartnerWebhook, Long> {

    @Query("""
            SELECT w FROM PartnerWebhook w
            JOIN FETCH w.station
            WHERE w.apiKey.id = :apiKeyId
            ORDER BY w.createdAt DESC, w.id DESC
            """)
    List<PartnerWebhook> findByApiKeyIdOrderByCreatedAtDesc(@Param("apiKeyId") Long apiKeyId);

    Optional<PartnerWebhook> findByIdAndApiKeyId(Long id, Long apiKeyId);

    long countByApiKeyId(Long apiKeyId);

    @Query("""
            SELECT w FROM PartnerWebhook w
            JOIN FETCH w.station
            JOIN FETCH w.apiKey
            WHERE w.active = true AND w.apiKey.active = true
            ORDER BY w.station.id ASC, w.id ASC
            """)
    List<PartnerWebhook> findActiveForDispatch();

    @Query("""
            SELECT w.apiKey.id AS apiKeyId, COUNT(w.id) AS total
            FROM PartnerWebhook w
            WHERE w.apiKey.id IN :apiKeyIds
            GROUP BY w.apiKey.id
            """)
    List<KeyWebhookCount> countByApiKeyIdIn(@Param("apiKeyIds") Collection<Long> apiKeyIds);

    interface KeyWebhookCount {
        Long getApiKeyId();

        long getTotal();
    }
}

