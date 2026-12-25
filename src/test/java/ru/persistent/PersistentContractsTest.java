package ru.persistent;

import org.junit.jupiter.api.Test;
import ru.persistent.array.PersistentArray;
import ru.persistent.array.PersistentList;
import ru.persistent.list.PersistentLinkedList;
import ru.persistent.map.PersistentHamtMap;
import ru.persistent.map.PersistentHashMap;
import ru.persistent.map.PersistentMap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class PersistentContractsTest {
    @Test
    void arrayHistoryMatchesArrayList() {
        checkListHistory(new PersistentArray<>(), new ArrayList<>());
    }

    @Test
    void linkedListHistoryMatchesLinkedList() {
        checkListHistory(new PersistentLinkedList<>(), new LinkedList<>());
    }

    @Test
    void rejectedIndicesLeaveLatestListUsable() {
        List<PersistentList<Integer>> lists = List.of(new PersistentArray<>(), new PersistentLinkedList<>());
        for (var empty : lists) {
            assertThrows(IndexOutOfBoundsException.class, () -> empty.get(0));
            assertThrows(IndexOutOfBoundsException.class, () -> empty.minus(0));
            assertThrows(IndexOutOfBoundsException.class, () -> empty.listIterator(-1));
            var one = empty.plus(0, 1);
            assertThrows(IndexOutOfBoundsException.class, () -> one.with(1, 2));
            assertThrows(IndexOutOfBoundsException.class, () -> empty.plus(2, 2));
            assertEquals(List.of(1, 2), one.plus(2));
        }
    }

    @Test
    void mapHistoryMatchesHashMap() {
        checkMapHistory(new PersistentHashMap<>());
    }

    @Test
    void hamtMapHistoryMatchesHashMap() {
        checkMapHistory(new PersistentHamtMap<>());
    }

    private void checkMapHistory(PersistentMap<Integer, Integer> current) {
        Random random = new Random(422);
        Map<Integer, Integer> reference = new HashMap<>();
        List<PersistentMap<Integer, Integer>> versions = new ArrayList<>();
        List<Map<Integer, Integer>> snapshots = new ArrayList<>();
        versions.add(current);
        snapshots.add(new HashMap<>(reference));

        for (int step = 0; step < 100; step++) {
            Integer key = step % 11 == 0 ? null : random.nextInt(32);
            Integer value = step % 7 == 0 ? null : step;
            if (random.nextInt(3) == 0) {
                current = current.minus(key);
                reference.remove(key);
            } else {
                current = current.plus(key, value);
                reference.put(key, value);
            }

            snapshots.add(new HashMap<>(reference));
            versions.add(current);
            for (int i = 0; i < versions.size(); i++) {
                String where = "after operation " + step + ", snapshot " + i;
                assertEquals(snapshots.get(i), versions.get(i), where);
                assertEquals(versions.get(i), snapshots.get(i), where);
                assertEquals(snapshots.get(i).hashCode(), versions.get(i).hashCode(), where);
            }
        }
    }

    @Test
    void readsVersionsThroughStandardJavaInterfaces() {
        PersistentList<Integer> list = new PersistentLinkedList<Integer>().plus(1).plus(2);
        assertEquals(3, list.stream().mapToInt(Integer::intValue).sum());
        PersistentMap<String, Integer> old = new PersistentHashMap<String, Integer>().plus("a", 1);
        var current = old.plus("b", 2);
        assertEquals(2L, current.entrySet().stream().count());
        assertThrows(IllegalStateException.class, () -> old.minus("missing"));
        PersistentMap<String, Integer> independent = new PersistentHashMap<>();
        assertEquals(Map.of("a", 3), independent.plus("a", 3));
        assertEquals(Map.of("a", 1), old);
    }

    @Test
    void twoSectionDocumentPreservesBothListImplementations() {
        PersistentList<String> array = PersistentArray.of("first", "second");
        PersistentList<String> linked = new PersistentLinkedList<String>().plus("first").plus("second");
        assertEquals(array, linked);
        assertEquals(linked, array);
        assertEquals(array.hashCode(), linked.hashCode());

        PersistentMap<String, PersistentList<String>> original =
                new PersistentHashMap<String, PersistentList<String>>().plus("array", array).plus("list", linked);
        var firstEdit = original.plus("array", array.with(0, "new"));
        var secondEdit = firstEdit.plus("list", linked.minus(1));

        assertEquals(List.of("first", "second"), original.get("array"));
        assertEquals(List.of("first", "second"), original.get("list"));
        assertEquals(List.of("new", "second"), firstEdit.get("array"));
        assertEquals(List.of("first", "second"), firstEdit.get("list"));
        assertEquals(List.of("new", "second"), secondEdit.get("array"));
        assertEquals(List.of("first"), secondEdit.get("list"));
    }

    private void checkListHistory(PersistentList<Integer> current, List<Integer> reference) {
        Random random = new Random(421);
        List<PersistentList<Integer>> versions = new ArrayList<>();
        List<List<Integer>> snapshots = new ArrayList<>();
        versions.add(current);
        snapshots.add(new ArrayList<>(reference));

        for (int step = 0; step < 100; step++) {
            int operation = reference.isEmpty() ? 0 : random.nextInt(4);
            Integer value = step % 7 == 0 ? null : random.nextInt(50);
            switch (operation) {
                case 0 -> {
                    int index = random.nextInt(reference.size() + 1);
                    current = current.plus(index, value);
                    reference.add(index, value);
                }
                case 1 -> {
                    int index = random.nextInt(reference.size());
                    current = current.with(index, value);
                    reference.set(index, value);
                }
                case 2 -> {
                    int index = random.nextInt(reference.size());
                    current = current.minus(index);
                    reference.remove(index);
                }
                case 3 -> {
                    current = current.plus(value);
                    reference.add(value);
                }
            }

            versions.add(current);
            snapshots.add(new ArrayList<>(reference));
            for (int i = 0; i < versions.size(); i++) {
                String where = "after operation " + step + ", snapshot " + i;
                assertEquals(snapshots.get(i), versions.get(i), where);
                assertEquals(versions.get(i), snapshots.get(i), where);
                assertEquals(snapshots.get(i).hashCode(), versions.get(i).hashCode(), where);
            }
        }
    }
}
