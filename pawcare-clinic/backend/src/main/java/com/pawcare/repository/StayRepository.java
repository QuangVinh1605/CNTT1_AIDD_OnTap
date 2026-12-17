package com.pawcare.repository;

import com.pawcare.entity.Stay;
import com.pawcare.model.KennelType;
import com.pawcare.model.StayStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StayRepository extends JpaRepository<Stay, Long> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT s FROM Stay s WHERE s.id = :id")
  Optional<Stay> findByIdForUpdate(@Param("id") Long id);
  List<Stay> findAllByOrderByIdAsc();

  List<Stay> findByPetNameContainingIgnoreCaseOrderByIdAsc(String petName);

  List<Stay> findByStatusOrderByIdAsc(StayStatus status);

  List<Stay> findByPetNameContainingIgnoreCaseAndStatusOrderByIdAsc(String petName, StayStatus status);

  long countByCheckInDateAndKennelTypeAndStatus(
      LocalDate checkInDate, KennelType kennelType, StayStatus status);

  List<Stay> findByCheckInDateAndStatusOrderByIdAsc(LocalDate checkInDate, StayStatus status);
}
