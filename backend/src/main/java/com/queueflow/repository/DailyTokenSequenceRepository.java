package com.queueflow.repository;

import com.queueflow.domain.DailyTokenSequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.time.LocalDate;
import java.util.Optional;

public interface DailyTokenSequenceRepository extends JpaRepository<DailyTokenSequence, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<DailyTokenSequence> findByDepartmentIdAndSeqDate(Long departmentId, LocalDate seqDate);
}
