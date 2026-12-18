package ru.persistent.history;

import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * Undo and redo for any persistent structure. The history keeps the current
 * version and two stacks of earlier versions: one for undo and one for redo.
 * Versions are never copied: a stack cell only refers to a version, so
 * {@link #undo()} and {@link #redo()} take O(1) time.
 * <p>The history works for any type of version: an array, a list, a map, or a
 * structure nested in another one. When a change inside a nested structure
 * produces a new version of the outer structure, one {@link #undo()} returns
 * the whole outer structure, including the inner one, to its previous state.
 * <p>A change made after {@link #undo()} is applied to an earlier version.
 * This requires a structure in which any version can be updated, such as
 * {@code PersistentHamtMap}. A partially persistent structure rejects such a
 * change with {@link IllegalStateException}; the history then stays as it was.
 *
 * @param <T> type of the versions, for example {@code PersistentMap<String, PersistentList<String>>}
 */
public final class History<T> {
    /** Immutable stack cell: a version and the rest of the stack below it. */
    private record Cell<T>(T version, Cell<T> below) { }

    private T current;
    private Cell<T> undoStack;
    private Cell<T> redoStack;

    /**
     * Starts a history at the given version, with nothing to undo or redo.
     *
     * @param initial first version
     */
    public History(T initial) {
        current = Objects.requireNonNull(initial, "initial version");
    }

    /**
     * Returns the version the user currently sees.
     *
     * @return the current version
     */
    public T current() {
        return current;
    }

    /**
     * Applies a change to the current version and makes the result current.
     * The previous version can be restored with {@link #undo()}. The redo stack
     * is cleared. If the change returns the same version object, nothing changed
     * and the history is left as it was.
     *
     * @param change computes the next version from the current one
     * @return the new current version
     * @throws RuntimeException whatever {@code change} throws; the history is then unchanged
     */
    public T apply(UnaryOperator<T> change) {
        T next = Objects.requireNonNull(change.apply(current), "change returned null");
        if (next == current) {
            return current;
        }
        undoStack = new Cell<>(current, undoStack);
        redoStack = null;
        current = next;
        return current;
    }

    /**
     * Tells whether {@link #undo()} has a version to return to.
     *
     * @return {@code true} if there is an earlier version
     */
    public boolean canUndo() {
        return undoStack != null;
    }

    /**
     * Tells whether {@link #redo()} has a version to return to.
     *
     * @return {@code true} if a version was undone and not replaced by a new change
     */
    public boolean canRedo() {
        return redoStack != null;
    }

    /**
     * Returns to the version before the last change.
     *
     * @return the new current version
     * @throws IllegalStateException if there is nothing to undo
     */
    public T undo() {
        if (undoStack == null) {
            throw new IllegalStateException("Nothing to undo");
        }
        redoStack = new Cell<>(current, redoStack);
        current = undoStack.version();
        undoStack = undoStack.below();
        return current;
    }

    /**
     * Repeats the last undone change.
     *
     * @return the new current version
     * @throws IllegalStateException if there is nothing to redo
     */
    public T redo() {
        if (redoStack == null) {
            throw new IllegalStateException("Nothing to redo");
        }
        undoStack = new Cell<>(current, undoStack);
        current = redoStack.version();
        redoStack = redoStack.below();
        return current;
    }
}
