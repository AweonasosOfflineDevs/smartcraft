package net.smartgo.smartcraft.worldgen;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;

/** Bounded, thread-safe immutable planning data; never retains a WorldGenRegion. */
final class SmartWorldgenCache {
    private SmartWorldgenCache() {}
    static <K, V> Cache<K, V> bounded(int size) {
        return CacheBuilder.newBuilder().maximumSize(size).build();
    }
    static <K, V> V get(Cache<K, V> cache, K key, Supplier<V> factory) {
        try { return cache.get(key, factory::get); }
        catch (ExecutionException exception) { throw new IllegalStateException("Unable to plan Smart terrain", exception.getCause()); }
    }
}
