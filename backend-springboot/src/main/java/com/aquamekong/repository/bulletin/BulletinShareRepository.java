package com.aquamekong.repository.bulletin;

import com.aquamekong.entity.bulletin.BulletinShare;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BulletinShareRepository extends JpaRepository<BulletinShare, Long> {

    @EntityGraph(attributePaths = {"user"})
    Optional<BulletinShare> findByTokenHash(String tokenHash);

    Optional<BulletinShare> findByUserIdAndRevokedAtIsNull(Long userId);
}
