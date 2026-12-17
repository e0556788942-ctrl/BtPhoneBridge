package com.phonelink.m393;

import org.junit.Test;
import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.Collections;

public class PeerUuidEvidenceTest {
    @Test public void observationsStayAttachedToTheirPeer() {
        PeerUuidEvidence evidence = new PeerUuidEvidence();
        evidence.record("phone", Arrays.asList("0000111f-0000-1000-8000-00805f9b34fb"));
        evidence.record("earbuds", Arrays.asList("0000111e-0000-1000-8000-00805f9b34fb"));

        assertTrue(evidence.peerAdvertised("phone", "0000111f-0000-1000-8000-00805f9b34fb"));
        assertFalse(evidence.peerAdvertised("phone", "0000111e-0000-1000-8000-00805f9b34fb"));
        assertTrue(evidence.peerAdvertised("earbuds", "0000111e-0000-1000-8000-00805f9b34fb"));
        assertFalse(evidence.peerAdvertised("earbuds", "0000111f-0000-1000-8000-00805f9b34fb"));
    }

    @Test public void recordsAreCaseInsensitiveAndDeduplicated() {
        PeerUuidEvidence evidence = new PeerUuidEvidence();
        String uuid = "0000111F-0000-1000-8000-00805F9B34FB";
        evidence.record("peer", Arrays.asList(uuid, uuid.toLowerCase(java.util.Locale.ROOT)));
        assertEquals(1, evidence.snapshot("peer").size());
    }

    @Test public void snapshotIsDefensiveAndClearRemovesAllPeers() {
        PeerUuidEvidence evidence = new PeerUuidEvidence();
        evidence.record("peer", Collections.singleton("uuid"));
        evidence.snapshot("peer").clear();
        assertEquals(1, evidence.snapshot("peer").size());
        evidence.clear();
        assertEquals(0, evidence.peerCount());
        assertFalse(evidence.peerAdvertised("peer", "uuid"));
    }
}
