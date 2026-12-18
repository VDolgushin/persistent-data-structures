package ru.persistent.array;

import java.util.List;
import java.util.function.UnaryOperator;

import ru.persistent.nested.Paths;

/**
 * Read-only Java {@link List} view with persistent update operations.
 * <p>Unlike mutating methods inherited from {@code List}, the methods declared
 * here return a new logical version and leave the previous version readable.
 * Standard mutating {@code List} operations are unsupported.
 *
 * @param <E> element type
 */
public interface PersistentList<E> extends List<E> {
    /**
     * Returns a version in which the element at {@code index} is replaced.
     *
     * @param index index of the element to replace
     * @param element replacement element (may be {@code null})
     * @return the new version
     * @throws IndexOutOfBoundsException if the index is outside the list
     * @throws IllegalStateException if this is not the latest version
     */
    PersistentList<E> with(int index, E element);

    /**
     * Returns a version with {@code element} appended to the end.
     *
     * @param element element to append (may be {@code null})
     * @return the new version
     * @throws IllegalStateException if this is not the latest version
     */
    PersistentList<E> plus(E element);

    /**
     * Returns a version with {@code element} inserted at {@code index}.
     * Existing elements at and after the index are shifted right.
     *
     * @param index insertion position, from zero through {@link #size()}
     * @param element element to insert (may be {@code null})
     * @return the new version
     * @throws IndexOutOfBoundsException if the position is outside the list
     * @throws IllegalStateException if this is not the latest version
     */
    PersistentList<E> plus(int index, E element);

    /**
     * Returns a version with the element at {@code index} removed.
     *
     * @param index index of the element to remove
     * @return the new version
     * @throws IndexOutOfBoundsException if the index is outside the list
     * @throws IllegalStateException if this is not the latest version
     */
    PersistentList<E> minus(int index);

    /**
     * Replaces the element at {@code index} with {@code change} applied to it.
     * The types are checked by the compiler, so nested structures can be
     * updated level by level without casts.
     *
     * @param index index of the element to change
     * @param change computes the new element from the current one
     * @return the new version
     * @throws IndexOutOfBoundsException if the index is outside the list
     */
    default PersistentList<E> update(int index, UnaryOperator<E> change) {
        return with(index, change.apply(get(index)));
    }

    /**
     * Returns the value at a path of keys and indices, see {@link Paths#getIn(Object, List)}.
     *
     * @param path keys of maps and indices of lists, from the outside in
     * @return the value, or {@code null} if a map on the way has no such key
     */
    default Object getIn(List<?> path) {
        return Paths.getIn(this, path);
    }

    /**
     * Returns the value at a path and checks its type, see {@link Paths#getIn(Object, List, Class)}.
     *
     * @param path keys of maps and indices of lists, from the outside in
     * @param type expected class of the value
     * @param <T> expected type of the value
     * @return the value, or {@code null} if there is none
     */
    default <T> T getIn(List<?> path, Class<T> type) {
        return Paths.getIn(this, path, type);
    }

    /**
     * Returns a version with the value at a path changed, see
     * {@link Paths#updateIn(Object, List, UnaryOperator)}.
     *
     * @param path keys of maps and indices of lists, from the outside in; not empty
     * @param change computes the new value from the current one; its type is not checked
     * @return the new version of this list
     */
    @SuppressWarnings("unchecked") // Paths.updateIn returns a new version of this same structure
    default PersistentList<E> updateIn(List<?> path, UnaryOperator<Object> change) {
        return (PersistentList<E>) Paths.updateIn(this, path, change);
    }
}
