package ru.persistent.map;

import java.util.Map;
import java.util.NoSuchElementException;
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
        assertEquals(Map.entry(b, 5), cursor.next());
        assertEquals(Map.entry(a, 111), cursor.next());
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

}
