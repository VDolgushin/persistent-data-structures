package ru.persistent;

import java.util.List;

import ru.persistent.array.PersistentList;
import ru.persistent.history.History;
import ru.persistent.list.PersistentLinkedList;
import ru.persistent.map.PersistentHamtMap;
import ru.persistent.map.PersistentMap;

/** Edits a document of sections with lines, then undoes and redoes the edits. */
public final class ExtraDemo {
    private ExtraDemo() { }

    /**
     * Prints every step of the editing session.
     *
     * @param args unused
     */
    public static void main(String[] args) {
        PersistentList<String> intro = new PersistentLinkedList<String>().plus("A").plus("B").plus("C");
        PersistentMap<String, PersistentList<String>> start =
                new PersistentHamtMap<String, PersistentList<String>>().plus("intro", intro);
        History<PersistentMap<String, PersistentList<String>>> doc = new History<>(start);
        print("start", doc.current());

        doc.apply(d -> d.update("intro", lines -> lines.with(1, "B2")));
        print("edit intro[1]", doc.current());

        doc.apply(d -> d.plus("outro", new PersistentLinkedList<String>().plus("Z")));
        print("add outro", doc.current());

        print("undo", doc.undo());
        print("undo", doc.undo());
        print("redo", doc.redo());

        doc.apply(d -> d.plus("notes", new PersistentLinkedList<String>().plus("N")));
        print("add notes", doc.current());
        System.out.println("can redo: " + doc.canRedo());

        System.out.println("getIn [intro, 1] = " + doc.current().getIn(List.of("intro", 1), String.class));
        System.out.println("start is unchanged: " + start);
    }

    private static void print(String step, PersistentMap<String, PersistentList<String>> version) {
        System.out.println(step + ": " + version);
    }
}
