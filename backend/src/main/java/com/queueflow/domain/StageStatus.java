package com.queueflow.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Lifecycle of one stage of a journey.
 * LOCKED -> WAITING -> CALLED -> IN_SERVICE -> COMPLETED, with SKIPPED / NO_SHOW / CANCELLED side exits.
 */
public enum StageStatus {
    LOCKED, WAITING, CALLED, IN_SERVICE, COMPLETED, SKIPPED, NO_SHOW, CANCELLED;

    /** Statuses that satisfy a dependency of a later stage. */
    public static final Set<StageStatus> SATISFIED = EnumSet.of(COMPLETED, SKIPPED);
    /** Statuses in which a counter is actively handling the customer. */
    public static final Set<StageStatus> ACTIVE_AT_COUNTER = EnumSet.of(CALLED, IN_SERVICE);
    /** Statuses that are final for the stage. */
    public static final Set<StageStatus> TERMINAL = EnumSet.of(COMPLETED, SKIPPED, CANCELLED);

    public boolean isSatisfied() {
        return SATISFIED.contains(this);
    }

    public boolean isTerminal() {
        return TERMINAL.contains(this);
    }
}
