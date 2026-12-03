package ru.persistent.array;

import java.util.List;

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
}
