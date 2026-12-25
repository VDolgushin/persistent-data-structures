package ru.persistent.nested;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import ru.persistent.array.PersistentArray;
import ru.persistent.array.PersistentList;
import ru.persistent.list.PersistentLinkedList;
import ru.persistent.map.PersistentHamtMap;
import ru.persistent.map.PersistentHashMap;
import ru.persistent.map.PersistentMap;

import static org.junit.jupiter.api.Assertions.*;

class PathsTest {
    private static PersistentMap<String, PersistentList<String>> document() {
        PersistentList<String> intro = new PersistentLinkedList<String>().plus("A").plus("B").plus("C");
        PersistentList<String> outro = PersistentArray.of("Z");
        return new PersistentHamtMap<String, PersistentList<String>>().plus("intro", intro).plus("outro", outro);
    }

    @Test
    void typedUpdateChecksTypesAtEveryLevel() {
        var doc = document();
        // The compiler knows that doc.get("intro") is PersistentList<String>
        // and that each line is a String: no casts are needed.
        var edited = doc.update("intro", lines -> lines.update(1, line -> line + "2"));

        assertEquals(List.of("A", "B2", "C"), edited.get("intro"));
        assertEquals(List.of("A", "B", "C"), doc.get("intro"));
        assertSame(doc.get("outro"), edited.get("outro"));
    }

    @Test
    void getInFollowsKeysAndIndices() {
        var doc = document();
        assertEquals("B", doc.getIn(List.of("intro", 1)));
        assertEquals("Z", doc.getIn(List.of("outro", 0), String.class));
        assertSame(doc, doc.getIn(List.of()));
        assertNull(doc.getIn(List.of("missing", 0)));
        assertThrows(IndexOutOfBoundsException.class, () -> doc.getIn(List.of("intro", 3)));
    }

    @Test
    void getInChecksTheTypeOfTheValue() {
        var doc = document();
        var error = assertThrows(ClassCastException.class, () -> doc.getIn(List.of("intro", 0), Integer.class));
        assertTrue(error.getMessage().contains("String"));
        assertNull(doc.getIn(List.of("missing"), Integer.class));
    }

    @Test
    void updateInCopiesOnlyThePathToTheRoot() {
        var doc = document();
        var edited = doc.updateIn(List.of("intro", 0), line -> "A!");

        assertEquals(List.of("A!", "B", "C"), edited.getIn(List.of("intro")));
        assertEquals(List.of("A", "B", "C"), doc.get("intro"));
        assertSame(doc.get("outro"), edited.get("outro"));
    }

    @Test
    void heterogeneousDataIsStoredAsObject() {
        PersistentMap<String, Object> user = new PersistentHashMap<String, Object>()
                .plus("name", "Ann")
                .plus("tags", new PersistentLinkedList<Object>().plus("admin"))
                .plus("address", new PersistentHamtMap<String, Object>().plus("city", "Tomsk"));

        var moved = user.updateIn(List.of("address", "city"), city -> "Novosibirsk");
        var tagged = moved.updateIn(List.of("tags", 0), tag -> tag + "-root");

        assertEquals("Tomsk", user.getIn(List.of("address", "city"), String.class));
        assertEquals("Novosibirsk", tagged.getIn(List.of("address", "city"), String.class));
        assertEquals("admin-root", tagged.getIn(List.of("tags", 0), String.class));
        assertEquals("Ann", tagged.getIn(List.of("name"), String.class));
    }

    @Test
    void updateInAddsAMissingKeyAtTheEnd() {
        PersistentMap<String, Object> empty = new PersistentHamtMap<>();
        var withCount = empty.updateIn(List.of("count"), old -> old == null ? 1 : (Integer) old + 1);
        var twice = withCount.updateIn(List.of("count"), old -> old == null ? 1 : (Integer) old + 1);
        assertEquals(Map.of("count", 1), withCount);
        assertEquals(Map.of("count", 2), twice);
    }

    @Test
    void badPathsAreRejected() {
        var doc = document();
        assertThrows(IllegalArgumentException.class, () -> doc.updateIn(List.of(), x -> x));
        assertThrows(IllegalArgumentException.class, () -> doc.getIn(List.of("intro", "first")));
        assertThrows(IllegalArgumentException.class, () -> doc.getIn(List.of("intro", 0, 0)));
        assertThrows(IllegalArgumentException.class, () -> doc.updateIn(List.of("missing", 0), x -> x));
        assertThrows(IndexOutOfBoundsException.class, () -> doc.updateIn(List.of("intro", 5), x -> x));
    }

    @Test
    void nullKeysCanBeUsedInAPath() {
        PersistentMap<String, Object> map = new PersistentHamtMap<String, Object>().plus(null, "value");
        assertEquals("value", map.getIn(Arrays.asList((Object) null)));
    }

    @Test
    void listsAtTheRootWorkToo() {
        PersistentList<PersistentList<Integer>> matrix = new PersistentLinkedList<PersistentList<Integer>>()
                .plus(PersistentArray.of(1, 2))
                .plus(PersistentArray.of(3, 4));
        assertEquals(4, matrix.getIn(List.of(1, 1), Integer.class));
        var changed = matrix.updateIn(List.of(1, 0), x -> 30);
        assertEquals(List.of(List.of(1, 2), List.of(30, 4)), changed);
        assertEquals(List.of(List.of(1, 2), List.of(3, 4)), matrix);
    }
}
