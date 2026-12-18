package ru.persistent.map;

import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

import ru.persistent.nested.Paths;

/**
 * A read-only mapping whose updates return new versions. Keys and values may be null.
 * Standard mutating Map methods and mutations through views throw
 * {@link UnsupportedOperationException}. Retain a version to read its mappings later.
 * <p>{@link PersistentHashMap} is partially persistent: only its latest version
 * can be updated. {@link PersistentHamtMap} is fully persistent: any version can be updated.
 *
 * @param <K> key type
 * @param <V> value type
 */
public interface PersistentMap<K, V> extends Map<K, V> {
    /**
     * Associates a key with a value, creating a version even for an equal mapping.
     * @param key key to store
     * @param value value to associate with the key
     * @return the new latest version
     * @throws IllegalStateException if this version is no longer the latest
     *         and the implementation is partially persistent
     */
    PersistentMap<K, V> plus(K key, V value);

    /**
     * Removes the mapping for a key.
     * @param key key to remove
     * @return the new version, or this version when the key is absent
     * @throws IllegalStateException if this version is no longer the latest
     *         and the implementation is partially persistent
     */
    PersistentMap<K, V> minus(K key);

    /**
     * Replaces the value of {@code key} with {@code change} applied to it.
     * The types are checked by the compiler, so nested structures can be
     * updated level by level without casts.
     *
     * @param key key whose value is changed; a missing key gives {@code null} to {@code change}
     * @param change computes the new value from the current one
     * @return the new version
     */
    default PersistentMap<K, V> update(K key, UnaryOperator<V> change) {
        return plus(key, change.apply(get(key)));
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
     * @return the new version of this map
     */
    @SuppressWarnings("unchecked") // Paths.updateIn returns a new version of this same structure
    default PersistentMap<K, V> updateIn(List<?> path, UnaryOperator<Object> change) {
        return (PersistentMap<K, V>) Paths.updateIn(this, path, change);
    }
}
