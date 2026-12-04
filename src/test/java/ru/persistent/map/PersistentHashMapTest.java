package ru.persistent.map;

import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PersistentHashMapTest {
    private record Key(String name) {
        @Override public int hashCode() { return 7; }
    }

    @Test
    void collidingKeysKeepIndependentHistories() {
        var a = new Key("А");
        var b = new Key("Б");
        PersistentMap<Key, Integer> empty = new PersistentHashMap<>();
        var old = empty.plus(a, 111).plus(b, 5);
        var cursor = old.entrySet().iterator();
        var updated = old.plus(new Key("А"), 222);
        var removed = updated.minus(a);

        assertEquals(111, old.get(a));
        assertEquals(222, updated.get(a));
        assertEquals(2, updated.size());
        assertEquals(Map.of(b, 5), removed);
        assertFalse(removed.containsKey(a));
        assertThrows(IllegalStateException.class, () -> old.minus(a));
        assertEquals(Map.of(a, 111, b, 5).entrySet(), Set.of(cursor.next(), cursor.next()));
        assertFalse(cursor.hasNext());
        assertThrows(NoSuchElementException.class, cursor::next);
    }

    @Test
    void distinguishesNullFromMissingKey() {
        var empty = new PersistentHashMap<String, Integer>();
        assertSame(empty, empty.minus("missing"));
        var one = empty.plus(null, null);
        assertTrue(one.containsKey(null));
        assertNull(one.get(null));
        assertFalse(one.containsKey("missing"));
        assertTrue(one.containsValue(null));
        assertSame(one, one.minus("missing"));
        var sameValue = one.plus(null, null);
        assertThrows(IllegalStateException.class, () -> one.minus("missing"));
        assertThrows(IllegalStateException.class, () -> one.plus(null, 3));
        assertTrue(sameValue.minus(null).isEmpty());
        assertEquals(1, one.size());
    }

    @Test
    void growsOnlyAboveThreeQuarters() {
        var six = new PersistentHashMap<Integer, Integer>();
        for (int i = 0; i < 6; i++) {
            six = six.plus(i * 16, i);
        }
        assertEquals(8, six.capacity());
        var replaced = six.plus(0, -1);
        assertEquals(8, replaced.capacity());
        var seven = replaced.plus(96, 6);
        assertEquals(16, seven.capacity());
        assertEquals(8, six.capacity());
        var latest = seven.minus(16).plus(32, 99);
        for (int i = 0; i < 6; i++) {
            assertEquals(i, six.get(i * 16));
        }
        assertEquals(-1, seven.get(0));
        assertEquals(1, seven.get(16));
        assertEquals(2, seven.get(32));
        assertEquals(6, seven.get(96));
        assertFalse(latest.containsKey(16));
        assertEquals(99, latest.get(32));
    }

    @Test
    void keysSharingABucketSplitAcrossTwoResizes() {
        var six = new PersistentHashMap<Integer, Integer>();
        // 0, 8, 16 and 24 share a bucket at capacity 8, then separate as it grows.
        for (int key : new int[]{0, 8, 16, 24, -1, Integer.MIN_VALUE}) {
            six = six.plus(key, key);
        }
        var expectedSix = Map.of(0, 0, 8, 8, 16, 16, 24, 24, -1, -1, Integer.MIN_VALUE, Integer.MIN_VALUE);
        var cursor = six.entrySet().iterator();
        var seen = new HashMap<Integer, Integer>();
        var first = cursor.next();
        seen.put(first.getKey(), first.getValue());

        var seven = six.plus(null, 7);
        var latest = seven;
        for (int key = 1; key <= 6; key++) {
            latest = latest.plus(key, key);
        }
        assertEquals(8, six.capacity());
        assertEquals(16, seven.capacity());
        assertEquals(32, latest.capacity());
        latest = latest.minus(8).plus(24, 240);
        assertTrue(seven.containsKey(8));
        assertEquals(24, seven.get(24));
        assertFalse(latest.containsKey(8));
        assertEquals(240, latest.get(24));
        assertEquals(7, latest.get(null));
        for (int key : new int[]{0, 16, -1, Integer.MIN_VALUE}) {
            assertEquals(key, latest.get(key));
        }
        cursor.forEachRemaining(entry -> assertNull(seen.put(entry.getKey(), entry.getValue())));
        assertEquals(expectedSix, seen);
        assertEquals(expectedSix, six);
    }

    @Test
    void throwingKeyComparisonLeavesTheLatestVersionUsable() {
        var latest = new PersistentHashMap<Object, Integer>().plus(7, 42);
        Object failingKey = new Object() {
            @Override public int hashCode() { return 7; }
            @Override public boolean equals(Object other) { throw new ArithmeticException(); }
        };
        assertThrows(ArithmeticException.class, () -> latest.plus(failingKey, 99));
        assertThrows(ArithmeticException.class, () -> latest.minus(failingKey));
        assertEquals(Map.of(7, 42), latest);
        assertEquals(Map.of(7, 42, 8, 43), latest.plus(8, 43));
    }

    @Test
    void resizingUsesTheHashRecordedAtInsertion() {
        class CountingKey {
            int calls;
            @Override public int hashCode() {
                calls++;
                return 0;
            }
        }
        var key = new CountingKey();
        var six = new PersistentHashMap<Object, Integer>().plus(key, 0);
        for (int i = 1; i < 6; i++) {
            six = six.plus(i, i);
        }
        int callsBeforeGrowth = key.calls;
        var seven = six.plus(6, 6);
        assertEquals(16, seven.capacity());
        assertEquals(callsBeforeGrowth, key.calls);
        assertEquals(0, six.get(key));
        assertEquals(0, seven.get(key));
    }

    @Test
    void removalRechecksTheVersionAfterComparingKeys() {
        var old = new PersistentHashMap<Object, Integer>().plus(7, 42);
        class UpdatingKey {
            PersistentHashMap<Object, Integer> inner;
            @Override public int hashCode() { return 7; }
            @Override public boolean equals(Object other) {
                inner = old.plus(8, 8);
                return false;
            }
        }
        var probe = new UpdatingKey();
        assertThrows(IllegalStateException.class, () -> old.minus(probe));
        assertEquals(Map.of(7, 42), old);
        assertEquals(Map.of(7, 42, 8, 8), probe.inner);
        assertEquals(Map.of(8, 8), probe.inner.minus(7));
    }

    @Test
    void standardViewsCannotMutate() {
        var empty = new PersistentHashMap<String, Integer>();
        var m = empty.plus("А", 1);
        assertThrows(UnsupportedOperationException.class, () -> m.put("А", 2));
        assertThrows(UnsupportedOperationException.class, () -> m.putIfAbsent("А", 2));
        assertThrows(UnsupportedOperationException.class, () -> empty.keySet().clear());
        assertThrows(UnsupportedOperationException.class, () -> m.values().remove(77));
        assertThrows(UnsupportedOperationException.class, () -> empty.entrySet().removeIf(x -> false));
        var it = m.entrySet().iterator();
        assertThrows(UnsupportedOperationException.class, () -> it.next().setValue(8));
        assertThrows(UnsupportedOperationException.class, it::remove);
        var entries = m.entrySet();
        var keys = m.keySet();
        var values = m.values();
        var latest = m.plus("А", 9).plus("Б", 2);
        assertEquals(Map.of("А", 1).entrySet(), entries);
        assertEquals(Map.of("А", 1).keySet(), keys);
        assertTrue(values.contains(1));
        assertFalse(values.contains(9));
        assertEquals(Map.of("А", 1), m);
        assertEquals(Map.of("А", 9, "Б", 2), latest);
    }

    @Test
    void standardMutatorsRejectEvenNoOps() {
        var m = new PersistentHashMap<String, Integer>();
        assertThrows(UnsupportedOperationException.class, m::clear);
        assertThrows(UnsupportedOperationException.class, () -> m.putAll(Map.of()));
        assertThrows(UnsupportedOperationException.class, () -> m.remove("missing"));
        assertThrows(UnsupportedOperationException.class, () -> m.remove("missing", 3));
        assertThrows(UnsupportedOperationException.class, () -> m.replace("missing", 3));
        assertThrows(UnsupportedOperationException.class, () -> m.replace("missing", 3, 4));
        assertThrows(UnsupportedOperationException.class, () -> m.replaceAll((k, v) -> v));
        assertThrows(UnsupportedOperationException.class, () -> m.compute("key", (k, v) -> null));
        assertThrows(UnsupportedOperationException.class, () -> m.computeIfAbsent("key", k -> null));
        assertThrows(UnsupportedOperationException.class, () -> m.computeIfPresent("key", (k, v) -> v));
        assertThrows(UnsupportedOperationException.class, () -> m.merge("key", 2, Integer::sum));
    }

    @Test
    void keyCallbacksCannotPublishOverAnotherUpdate() {
        var map = new PersistentHashMap<Object, Integer>();
        class UpdatingKey {
            PersistentHashMap<Object, Integer> inner;
            @Override public int hashCode() {
                inner = map.plus("inner", 1);
                return 0;
            }
        }
        var key = new UpdatingKey();
        assertThrows(IllegalStateException.class, () -> map.plus(key, 2));
        assertTrue(map.isEmpty());
        assertEquals(Map.of("inner", 1), key.inner);
        assertEquals(Map.of("inner", 1, "next", 2), key.inner.plus("next", 2));
    }

}
