package ru.persistent.internal;

import java.util.Arrays;

/**
 * Internal fat field storing an ordered history of {@code (version, value)}
 * entries. Reads return the value from the greatest recorded version not
 * greater than the requested version.
 *
 * @param <T> type of values stored in the field
 */
public final class FatField<T> {
    private long[] versions = new long[2];
    private Object[] values = new Object[2];
    private int count;

    public FatField() { }

    public FatField(long initialVersion, T initialValue) {
        write(initialVersion, initialValue);
    }

    @SuppressWarnings("unchecked")
    public T read(long version) {
        int low = 0;
        int high = count - 1;
        int answer = -1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            if (versions[mid] <= version) {
                answer = mid;
                low = mid + 1;
            } else {
                high = mid - 1;
            }
        }
        return answer < 0 ? null : (T) values[answer];
    }

    public void write(long version, T value) {
        if (count > 0 && versions[count - 1] >= version) {
            throw new IllegalStateException("FatField versions must be strictly increasing");
        }
        if (count == versions.length) {
            int newLength = versions.length * 2;
            versions = Arrays.copyOf(versions, newLength);
            values = Arrays.copyOf(values, newLength);
        }
        versions[count] = version;
        values[count] = value;
        count++;
    }
}
