package com.queueflow.domain;

/** Customer priority. Higher rank is served first; within the same rank the longest-waiting ticket wins. */
public enum Priority {
    NORMAL(0), PRIORITY(1), EMERGENCY(2);

    private final int rank;

    Priority(int rank) {
        this.rank = rank;
    }

    public int rank() {
        return rank;
    }
}
