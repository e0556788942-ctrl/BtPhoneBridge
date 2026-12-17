package com.phonelink.m393;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Keeps SDP UUID observations attached to the peer that advertised them.
 * Keys must be stable device identifiers supplied by the caller; never export them.
 */
public final class PeerUuidEvidence {
    private final Map<String, Set<String>> uuidsByPeer = new LinkedHashMap<>();

    public synchronized void record(String peerKey, Iterable<String> uuids) {
        if (peerKey == null || peerKey.trim().isEmpty() || uuids == null) return;
        Set<String> values = uuidsByPeer.computeIfAbsent(peerKey, k -> new LinkedHashSet<>());
        for (String uuid : uuids) {
            if (uuid != null && !uuid.trim().isEmpty()) {
                values.add(uuid.toLowerCase(java.util.Locale.ROOT));
            }
        }
    }

    public synchronized boolean peerAdvertised(String peerKey, String uuid) {
        if (peerKey == null || uuid == null) return false;
        Set<String> values = uuidsByPeer.get(peerKey);
        return values != null && values.contains(uuid.toLowerCase(java.util.Locale.ROOT));
    }

    public synchronized Set<String> snapshot(String peerKey) {
        Set<String> values = uuidsByPeer.get(peerKey);
        return values == null ? new LinkedHashSet<>() : new LinkedHashSet<>(values);
    }

    public synchronized int peerCount() {
        return uuidsByPeer.size();
    }

    public synchronized void clear() {
        uuidsByPeer.clear();
    }
}
