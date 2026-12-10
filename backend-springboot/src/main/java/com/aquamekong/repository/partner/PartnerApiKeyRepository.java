package com.aquamekong.repository.partner;

import com.aquamekong.entity.partner.PartnerApiKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PartnerApiKeyRepository extends JpaRepository<PartnerApiKey, Long> {

    Optional<PartnerApiKey> findByKeyPrefix(String keyPrefix);

    List<PartnerApiKey> findAllByOrderByCreatedAtDesc();
}

