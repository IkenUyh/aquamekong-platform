package com.aquamekong.repository.field;

import com.aquamekong.entity.field.FieldFertilizerSchedule;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FieldFertilizerScheduleRepository extends JpaRepository<FieldFertilizerSchedule, Long> {

    @EntityGraph(attributePaths = "fertilizer")
    List<FieldFertilizerSchedule> findByFieldIdOrderByPlannedOnAscIdAsc(Long fieldId);

    long countByFieldId(Long fieldId);

    @EntityGraph(attributePaths = "fertilizer")
    Optional<FieldFertilizerSchedule> findByIdAndFieldId(Long id, Long fieldId);
}
