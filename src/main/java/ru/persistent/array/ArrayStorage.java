package ru.persistent.array;

import ru.persistent.internal.FatField;

/**
 * Shared implementation storage for all versions of one persistent array.
 * The storage itself is mutable, but every logical element and the size are
 * accessed through versioned fat fields.
 *
 * @param <E> element type
 */
final class ArrayStorage<E> {
    private FatField<E>[] cells;
    private final FatField<Integer> size;
    private long latestVersion;

    @SuppressWarnings("unchecked")
    ArrayStorage(int initialCapacity) {
        this(initialCapacity, 0);
    }

    ArrayStorage(int initialCapacity, int initialSize) {
        size = new FatField<>(0L, initialSize);
        int capacity = Math.max(1, initialCapacity);
        cells = (FatField<E>[]) new FatField<?>[capacity];
        for (int i = 0; i < capacity; i++) {
            cells[i] = new FatField<>();
        }
    }

    long latestVersion() {
        return latestVersion;
    }

    int sizeAt(long version) {
        return size.read(version);
    }

    E get(int index, long version) {
        return cells[index].read(version);
    }

    void ensureCapacity(int required) {
        if (required <= cells.length) return;
        int capacity = cells.length;
        while (capacity < required) {
            capacity = Math.max(capacity + 1, capacity * 2);
        }
        @SuppressWarnings("unchecked")
        FatField<E>[] expanded = (FatField<E>[]) new FatField<?>[capacity];
        System.arraycopy(cells, 0, expanded, 0, cells.length);
        for (int i = cells.length; i < capacity; i++) {
            expanded[i] = new FatField<>();
        }
        cells = expanded;
    }

    long beginMutation() {
        return latestVersion + 1;
    }

    void writeCell(int index, long version, E value) {
        cells[index].write(version, value);
    }

    void writeSize(long version, int newSize) {
        size.write(version, newSize);
    }

    void finishMutation(long version) {
        if (version != latestVersion + 1) {
            throw new IllegalStateException("Unexpected version number");
        }
        latestVersion = version;
    }
}
