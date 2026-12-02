package com.queueflow.engine;

import com.queueflow.domain.DailyTokenSequence;
import com.queueflow.domain.Department;
import com.queueflow.repository.DailyTokenSequenceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/** Issues human-friendly tokens per department per day: LAB-001, LAB-002, ... */
@Service
public class TokenNumberService {

    private final DailyTokenSequenceRepository sequences;

    public TokenNumberService(DailyTokenSequenceRepository sequences) {
        this.sequences = sequences;
    }

    /** Caller must hold the department lock, which serialises creation of the day's sequence row. */
    @Transactional(propagation = Propagation.MANDATORY)
    public String nextToken(Department department) {
        LocalDate today = LocalDate.now();
        DailyTokenSequence seq = sequences.findByDepartmentIdAndSeqDate(department.getId(), today)
                .orElseGet(() -> sequences.saveAndFlush(new DailyTokenSequence(department.getId(), today)));
        return "%s-%03d".formatted(department.getCode(), seq.next());
    }
}
