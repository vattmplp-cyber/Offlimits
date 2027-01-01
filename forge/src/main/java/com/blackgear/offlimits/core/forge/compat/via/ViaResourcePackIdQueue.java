package com.blackgear.offlimits.core.forge.compat.via;

import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The 1.20.3 -> 1.20.2 ViaBackwards bridge stores one resource-pack UUID per
 * UserConnection. A second push can overwrite it before the first status
 * response arrives. Keep the UUID storage objects in push order for the legacy
 * 1.16.5 client, whose status packet cannot carry the original UUID.
 *
 * Store only the public StorableObject interface here. The concrete storage
 * class is a Java record in the published ViaBackwards artifact and references
 * ViaForge's Java-16 record compatibility stubs; loading its type in this
 * Java-8 compile classpath would require those stubs.
 */
public final class ViaResourcePackIdQueue {
    private static final int MAX_PENDING_PACKS = 32;
    private static final String RESOURCE_PACK_STORAGE =
        "com.viaversion.viabackwards.protocol.v1_20_3to1_20_2.storage.ResourcepackIDStorage";
    private static final Map<UserConnection, Deque<StorableObject>> PENDING =
        Collections.synchronizedMap(new WeakHashMap<UserConnection, Deque<StorableObject>>());

    private ViaResourcePackIdQueue() {
    }

    public static boolean isResourcePackStorage(StorableObject storage) {
        return storage != null && RESOURCE_PACK_STORAGE.equals(storage.getClass().getName());
    }

    public static void enqueue(UserConnection connection, StorableObject storage) {
        if (connection == null || !isResourcePackStorage(storage)) {
            return;
        }
        synchronized (PENDING) {
            Deque<StorableObject> queue = PENDING.get(connection);
            if (queue == null) {
                queue = new ArrayDeque<StorableObject>();
                PENDING.put(connection, queue);
            }
            while (queue.size() >= MAX_PENDING_PACKS) {
                queue.removeFirst();
            }
            queue.addLast(storage);
        }
    }

    public static StorableObject poll(UserConnection connection) {
        if (connection == null) {
            return null;
        }
        synchronized (PENDING) {
            Deque<StorableObject> queue = PENDING.get(connection);
            if (queue == null) {
                return null;
            }
            StorableObject storage = queue.pollFirst();
            if (queue.isEmpty()) {
                PENDING.remove(connection);
            }
            return storage;
        }
    }
}
