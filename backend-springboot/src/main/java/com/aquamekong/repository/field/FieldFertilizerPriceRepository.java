package com.aquamekong.repository.field;

import com.aquamekong.entity.field.FieldFertilizerPrice;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FieldFertilizerPriceRepository extends JpaRepository<FieldFertilizerPrice, Long> {

    @EntityGraph(attributePaths = "fertilizer")
    List<FieldFertilizerPrice> findByFieldId(Long fieldId);

    Optional<FieldFertilizerPrice> findByFieldIdAndFertilizerCode(Long fieldId, String code);
}
