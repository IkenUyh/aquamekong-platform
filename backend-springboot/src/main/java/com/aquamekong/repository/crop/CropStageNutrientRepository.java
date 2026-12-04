package com.aquamekong.repository.crop;

import com.aquamekong.entity.crop.CropStageNutrient;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CropStageNutrientRepository extends JpaRepository<CropStageNutrient, Long> {

    Optional<CropStageNutrient> findByCropStageId(Long cropStageId);
}
