package ru.persistent.internal;

import java.math.BigDecimal;
import java.util.TreeMap;

/**
 * Ordered marker sequence used by fully persistent fat-node structures.
 * A child version is inserted immediately after its parent's start marker.
 */
public final class VersionTimeline {
    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    private final TreeMap<BigDecimal, Boolean> markers = new TreeMap<>();
    private final Version root;

    public VersionTimeline() {
        BigDecimal start = BigDecimal.ZERO;
        BigDecimal end = BigDecimal.ONE;
        markers.put(start, Boolean.TRUE);
        markers.put(end, Boolean.TRUE);
        root = new Version(start, end);
    }

    public Version root() {
        return root;
    }

    /**
     * Inserts a child as S_child, E_child immediately after S_parent.
     * Dyadic decimal labels preserve order without relabeling existing markers.
     */
    public synchronized Version child(Version parent) {
        BigDecimal successor = markers.higherKey(parent.start);
        if (successor == null) {
            throw new IllegalStateException("Parent start marker is not in this timeline");
        }
        BigDecimal start = midpoint(parent.start, successor);
        BigDecimal end = midpoint(start, successor);
        markers.put(start, Boolean.TRUE);
        markers.put(end, Boolean.TRUE);
        return new Version(start, end);
    }

    private static BigDecimal midpoint(BigDecimal left, BigDecimal right) {
        return left.add(right).divide(TWO);
    }

    public static final class Version {
        private final BigDecimal start;
        private final BigDecimal end;

        private Version(BigDecimal start, BigDecimal end) {
            this.start = start;
            this.end = end;
        }

        BigDecimal startLabel() {
            return start;
        }

        BigDecimal endLabel() {
            return end;
        }
    }
}
