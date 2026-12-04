package ru.persistent.array;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import static org.junit.jupiter.api.Assertions.*;

class PersistentArrayTest {
    @Test void createsAndReadsVersions() {
        PersistentArray<Integer> v1 = PersistentArray.of(1, 2, 3);
        PersistentArray<Integer> v2 = v1.with(1, 20);
        assertEquals(List.of(1, 2, 3), v1);
        assertEquals(List.of(1, 20, 3), v2);
        assertEquals(0, v1.version());
        assertEquals(1, v2.version());
    }

    @Test void supportsAppendInsertAndRemove() {
        PersistentArray<Integer> v1 = PersistentArray.of(1, 3);
        PersistentArray<Integer> v2 = v1.plus(4);
        PersistentArray<Integer> v3 = v2.plus(1, 2);
        PersistentArray<Integer> v4 = v3.minus(2);
        assertEquals(List.of(1, 3), v1);
        assertEquals(List.of(1, 3, 4), v2);
        assertEquals(List.of(1, 2, 3, 4), v3);
        assertEquals(List.of(1, 2, 4), v4);
    }

    @Test void rejectsMutationOfOldVersion() {
        PersistentArray<Integer> v1 = PersistentArray.of(1, 2);
        PersistentArray<Integer> v2 = v1.plus(3);
        assertThrows(IllegalStateException.class, () -> v1.with(0, 9));
        assertThrows(IllegalStateException.class, () -> v1.plus(4));
        assertEquals(List.of(1, 2), v1);
        assertEquals(List.of(1, 2, 3), v2);
    }

    @Test void rejectsStandardListMutationMethods() {
        PersistentArray<Integer> array = PersistentArray.of(1, 2, 3);
        assertThrows(UnsupportedOperationException.class, () -> array.add(4));
        assertThrows(UnsupportedOperationException.class, () -> array.set(0, 9));
        assertThrows(UnsupportedOperationException.class, () -> array.remove(0));
        assertThrows(UnsupportedOperationException.class, array::clear);
    }

    @Test void iteratorsAndSubListsAreReadOnly() {
        PersistentArray<Integer> array = PersistentArray.of(1, 2, 3);
        Iterator<Integer> iterator = array.iterator();
        iterator.next();
        assertThrows(UnsupportedOperationException.class, iterator::remove);
        ListIterator<Integer> listIterator = array.listIterator();
        listIterator.next();
        assertThrows(UnsupportedOperationException.class, () -> listIterator.set(10));
        assertThrows(UnsupportedOperationException.class, () -> listIterator.add(10));
        List<Integer> sub = array.subList(0, 2);
        assertEquals(List.of(1, 2), sub);
        assertThrows(UnsupportedOperationException.class, () -> sub.clear());
        List<Integer> sub2 = sub.subList(0, 2);
        assertEquals(List.of(1, 2), sub2);
        assertThrows(UnsupportedOperationException.class, () -> sub2.clear());
        ListIterator<Integer> subListIterator = sub.listIterator();
        subListIterator.next();
        assertThrows(UnsupportedOperationException.class, () -> subListIterator.set(10));
        assertThrows(UnsupportedOperationException.class, () -> subListIterator.add(10));
    }

    @Test void worksWithStandardListOperations() {
        PersistentArray<Integer> array = PersistentArray.of(1, 2, 3);
        assertEquals(List.of(1, 2, 3), new ArrayList<>(array));

        assertEquals(6, array.stream().mapToInt(Integer::intValue).sum());
        assertTrue(array.contains(2));
        assertEquals(List.of(1, 2, 3).hashCode(), array.hashCode());
    }

    @Test void growsBeyondInitialCapacity() {
        PersistentArray<Integer> array = new PersistentArray<>();
        for (int i = 0; i < 100; i++) array = array.plus(i);
        assertEquals(100, array.size());
        for (int i = 0; i < 100; i++) assertEquals(i, array.get(i));
    }

    @Test void handlesNullElements() {
        PersistentArray<String> array = PersistentArray.of("a", null, "c");
        assertNull(array.get(1));
        assertEquals(java.util.Arrays.asList("a", null, "c"), java.util.Arrays.asList(array.toArray()));
    }
}
