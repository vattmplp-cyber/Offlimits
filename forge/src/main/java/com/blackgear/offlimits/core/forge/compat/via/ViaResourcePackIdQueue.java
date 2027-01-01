package com.blackgear.offlimits.core.forge.compat.via;

import com.viaversion.viabackwards.protocol.v1_20_3to1_20_2.storage.ResourcepackIDStorage;
import com.viaversion.viaversion.api.connection.UserConnection;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The 1.20.3 -> 1.20.2 ViaBackwards bridge stores one resource-pack UUID per
 * UserConnection. A second push can overwrite it before the first status
 * response arrives. Keep the UUIDs in push order for the legacy 1.16.5 client,
 * whose status packet cannot carry the original UUID.
 */
public final class ViaResourcePackIdQueue {
    private static final int MAX_PENDING_PACKS = 32;
    private static final Map<UserConnection, Deque<ResourcepackIDStorage>> PENDING =
        Collections.synchronizedMap(new WeakHashMap<UserConnection, Deque<ResourcepackIDStorage>>());

    private ViaResourcePackIdQueue() {
    }

    public static void enqueue(UserConnection connection, ResourcepackIDStorage storage) {
        if (connection == null || storage == null) {
            return;
        }
        synchronized (PENDING) {
            Deque<ResourcepackIDStorage> queue = PENDING.get(connection);
            if (queue == null) {
                queue = new ArrayDeque<ResourcepackIDStorage>();
                PENDING.put(connection, queue);
            }
            while (queue.size() >= MAX_PENDING_PACKS) {
                queue.removeFirst();
            }
            queue.addLast(storage);
        }
    }

    public static ResourcepackIDStorage poll(UserConnection connection) {
        if (connection == null) {
            return null;
        }
        synchronized (PENDING) {
            Deque<ResourcepackIDStorage> queue = PENDING.get(connection);
            if (queue == null) {
                return null;
            }
            ResourcepackIDStorage storage = queue.pollFirst();
            if (queue.isEmpty()) {
                PENDING.remove(connection);
            }
            return storage;
        }
    }
}
