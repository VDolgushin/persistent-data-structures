package ru.persistent.map;

import java.util.Map;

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
}
