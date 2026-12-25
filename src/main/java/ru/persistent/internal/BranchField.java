package ru.persistent.internal;

import java.math.BigDecimal;
import java.util.Map;
import java.util.TreeMap;

/**
 * A fat field indexed by the ordered start/end markers of a version tree.
 * A branch write stores the new value at the child's start and restores the
 * parent's value at the child's end, isolating sibling branches.
 */
public final class BranchField<T> {
    private final TreeMap<BigDecimal, T> history = new TreeMap<>();

    public BranchField(VersionTimeline.Version initialVersion, T initialValue) {
        initialize(initialVersion, initialValue);
    }

    public T read(VersionTimeline.Version version) {
        Map.Entry<BigDecimal, T> entry = history.floorEntry(version.startLabel());
        return entry == null ? null : entry.getValue();
    }

    /** Initializes a field belonging to a node first created in this version. */
    public void initialize(VersionTimeline.Version version, T value) {
        history.put(version.startLabel(), value);
    }

    /**
     * Writes in a child branch and restores the value visible in the parent
     * at the child's end marker.
     */
    public void write(VersionTimeline.Version parent,
                      VersionTimeline.Version child,
                      T newValue) {
        T previous = read(parent);
        history.put(child.startLabel(), newValue);
        history.put(child.endLabel(), previous);
    }
}
