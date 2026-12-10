package com.aquamekong.repository.crop;

import com.aquamekong.entity.crop.Fertilizer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FertilizerRepository extends JpaRepository<Fertilizer, Long> {

    List<Fertilizer> findAllByOrderBySortOrderAsc();

    Optional<Fertilizer> findByCode(String code);
}
