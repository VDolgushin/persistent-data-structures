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

    @Test void oldVersionsCanCreateIndependentBranches() {
        PersistentArray<Integer> base = PersistentArray.of(1, 2, 3);
        PersistentArray<Integer> first = base.with(0, 10);
        PersistentArray<Integer> second = base.with(1, 20);
        PersistentArray<Integer> appended = base.plus(4);
        PersistentArray<Integer> inserted = base.plus(1, 99);
        PersistentArray<Integer> removed = base.minus(1);

        assertEquals(List.of(1, 2, 3), base);
        assertEquals(List.of(10, 2, 3), first);
        assertEquals(List.of(1, 20, 3), second);
        assertEquals(List.of(1, 2, 3, 4), appended);
        assertEquals(List.of(1, 99, 2, 3), inserted);
        assertEquals(List.of(1, 3), removed);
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
        assertThrows(UnsupportedOperationException.class, sub::clear);
        List<Integer> sub2 = sub.subList(0, 2);
        assertEquals(List.of(1, 2), sub2);
        assertThrows(UnsupportedOperationException.class, sub2::clear);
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
    @Test void indexedInsertionsAndRemovalsPreserveAllBranches() {
        java.util.Random random = new java.util.Random(20261225);
        PersistentArray<Integer> current = new PersistentArray<>();
        List<Integer> reference = new ArrayList<>();
        List<PersistentArray<Integer>> versions = new ArrayList<>();
        List<List<Integer>> snapshots = new ArrayList<>();
        versions.add(current);
        snapshots.add(new ArrayList<>(reference));

        for (int step = 0; step < 2500; step++) {
            int operation = reference.isEmpty() ? 0 : random.nextInt(3);
            if (operation == 0) {
                int index = random.nextInt(reference.size() + 1);
                int value = random.nextInt();
                current = current.plus(index, value);
                reference.add(index, value);
            } else if (operation == 1) {
                int index = random.nextInt(reference.size());
                int value = random.nextInt();
                current = current.with(index, value);
                reference.set(index, value);
            } else {
                int index = random.nextInt(reference.size());
                current = current.minus(index);
                reference.remove(index);
            }

            if (step % 25 == 0) {
                versions.add(current);
                snapshots.add(new ArrayList<>(reference));
            }
            assertEquals(reference, current, "current version at step " + step);
        }

        for (int i = 0; i < versions.size(); i++) {
            assertEquals(snapshots.get(i), versions.get(i), "saved version " + i);
        }
    }

    @Test void indexedUpdatesCrossMultipleTreeLevels() {
        PersistentArray<Integer> original = new PersistentArray<>();
        for (int i = 0; i < 40_000; i++) original = original.plus(i);

        PersistentArray<Integer> edited = original
                .plus(0, -1)
                .plus(1_000, -2)
                .plus(16_384, -3)
                .plus(39_999, -4)
                .minus(20_000)
                .minus(1)
                .minus(0);

        assertEquals(40_000, original.size());
        for (int i = 0; i < original.size(); i++) {
            assertEquals(i, original.get(i), "original index " + i);
        }
        assertEquals(40_001, edited.size());
        assertEquals(-2, edited.get(998));
        assertEquals(-3, edited.get(16_382));
        assertEquals(-4, edited.get(39_996));
    }

}
