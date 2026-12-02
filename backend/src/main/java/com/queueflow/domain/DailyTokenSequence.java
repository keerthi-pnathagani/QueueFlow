package com.queueflow.domain;

import jakarta.persistence.*;

import java.time.LocalDate;

/** Per-department, per-day token counter (LAB-001, LAB-002, ...). */
@Entity
@Table(name = "daily_token_sequences")
public class DailyTokenSequence {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "department_id", nullable = false)
    private Long departmentId;

    @Column(name = "seq_date", nullable = false)
    private LocalDate seqDate;

    @Column(name = "last_number", nullable = false)
    private int lastValue;

    protected DailyTokenSequence() {
    }

    public DailyTokenSequence(Long departmentId, LocalDate seqDate) {
        this.departmentId = departmentId;
        this.seqDate = seqDate;
    }

    public int next() {
        return ++lastValue;
    }

    public Long getId() { return id; }
    public Long getDepartmentId() { return departmentId; }
    public LocalDate getSeqDate() { return seqDate; }
    public int getLastValue() { return lastValue; }
}
