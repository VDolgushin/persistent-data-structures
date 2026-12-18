package ru.persistent.nested;

import java.util.List;
import java.util.function.UnaryOperator;

import ru.persistent.array.PersistentList;
import ru.persistent.map.PersistentMap;

/**
 * Reading and updating nested persistent structures by a path of keys and
 * indices. A step into a {@link PersistentMap} is a key; a step into a
 * {@link PersistentList} is an {@code Integer} index. An update creates new
 * versions of every structure on the path from the changed value up to the
 * root and shares everything else.
 * <p>The structures also expose these operations as {@code getIn} and
 * {@code updateIn} methods.
 */
public final class Paths {
    private Paths() { }

    /**
     * Returns the value found by following {@code path} from {@code root}.
     * An empty path returns {@code root}.
     *
     * @param root structure to start from
     * @param path keys of maps and indices of lists, from the outside in
     * @return the value, or {@code null} if a map on the way has no such key
     * @throws IndexOutOfBoundsException if an index is outside its list
     * @throws IllegalArgumentException if the path goes through a value that is
     *         neither a map nor a list, or uses a non-integer step for a list
     */
    public static Object getIn(Object root, List<?> path) {
        Object current = root;
        for (int depth = 0; depth < path.size(); depth++) {
            if (current == null) {
                return null;
            }
            current = child(current, path, depth);
        }
        return current;
    }

    /**
     * Returns the value at {@code path} after checking that it has the expected type.
     *
     * @param root structure to start from
     * @param path keys of maps and indices of lists, from the outside in
     * @param type expected class of the value
     * @param <T> expected type of the value
     * @return the value, or {@code null} if there is none
     * @throws ClassCastException if the value is not an instance of {@code type}
     * @throws IndexOutOfBoundsException if an index is outside its list
     * @throws IllegalArgumentException if the path cannot be followed
     */
    public static <T> T getIn(Object root, List<?> path, Class<T> type) {
        Object value = getIn(root, path);
        if (value != null && !type.isInstance(value)) {
            throw new ClassCastException("Value at " + path + " is " + value.getClass().getSimpleName()
                    + ", not " + type.getSimpleName());
        }
        return type.cast(value);
    }

    /**
     * Replaces the value at {@code path} with {@code change} applied to it and
     * returns the new version of {@code root}. A missing map key is passed to
     * {@code change} as {@code null} and then added. The old versions of all
     * structures on the path are left unchanged.
     *
     * @param root structure to start from
     * @param path keys of maps and indices of lists, from the outside in; not empty
     * @param change computes the new value from the current one
     * @return the new version of {@code root}
     * @throws IllegalArgumentException if the path is empty or cannot be followed
     * @throws IndexOutOfBoundsException if an index is outside its list
     * @throws IllegalStateException if a structure on the path cannot be updated
     *         in this version (partial persistence)
     */
    public static Object updateIn(Object root, List<?> path, UnaryOperator<Object> change) {
        if (path.isEmpty()) {
            throw new IllegalArgumentException("Path must not be empty");
        }
        return updateFrom(root, path, 0, change);
    }

    private static Object updateFrom(Object node, List<?> path, int depth, UnaryOperator<Object> change) {
        Object old = child(node, path, depth);
        Object updated = depth == path.size() - 1
                ? change.apply(old)
                : updateFrom(old, path, depth + 1, change);
        return withChild(node, path, depth, updated);
    }

    private static Object child(Object node, List<?> path, int depth) {
        if (node instanceof PersistentMap<?, ?> map) {
            return map.get(path.get(depth));
        }
        if (node instanceof PersistentList<?> list) {
            return list.get(index(path, depth));
        }
        throw notStructure(node, path, depth);
    }

    @SuppressWarnings("unchecked") // child() has already checked that node is a map or a list
    private static Object withChild(Object node, List<?> path, int depth, Object value) {
        if (node instanceof PersistentMap<?, ?> map) {
            return ((PersistentMap<Object, Object>) map).plus(path.get(depth), value);
        }
        return ((PersistentList<Object>) node).with(index(path, depth), value);
    }

    private static int index(List<?> path, int depth) {
        if (path.get(depth) instanceof Integer index) {
            return index;
        }
        throw new IllegalArgumentException("Step " + depth + " of " + path + " goes into a list and must be an Integer");
    }

    private static IllegalArgumentException notStructure(Object node, List<?> path, int depth) {
        String found = node == null ? "nothing" : node.getClass().getSimpleName();
        return new IllegalArgumentException("Step " + depth + " of " + path + " goes into " + found
                + ", but only maps and lists can be walked");
    }
}
