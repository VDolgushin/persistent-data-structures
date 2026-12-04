package ru.persistent;

import ru.persistent.array.PersistentList;
import ru.persistent.list.PersistentLinkedList;
import ru.persistent.map.PersistentHashMap;
import ru.persistent.map.PersistentMap;

import java.util.ListIterator;

/** Shows two versions of a document whose sections contain lines of text. */
public final class BaseDemo {
    private BaseDemo() { }

    /**
     * Prints the original section, its edited version and its lines in reverse.
     *
     * @param args unused
     */
    public static void main(String[] args) {
        PersistentList<String> original = new PersistentLinkedList<String>()
                .plus("A").plus("B").plus("C");
        PersistentMap<String, PersistentList<String>> document =
                new PersistentHashMap<String, PersistentList<String>>().plus("intro", original);

        PersistentList<String> edited = original.minus(1);
        PersistentMap<String, PersistentList<String>> revised = document.plus("intro", edited);

        System.out.println(document.get("intro"));
        System.out.println(revised.get("intro"));
        ListIterator<String> cursor = edited.listIterator(edited.size());
        while (cursor.hasPrevious()) {
            System.out.println(cursor.previous());
        }
    }
}
