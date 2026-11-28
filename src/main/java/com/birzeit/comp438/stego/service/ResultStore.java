package com.birzeit.comp438.stego.service;


import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ResultStore {

    public static final int TTL_MINUTES = 30;

    public record Artefact(byte[] data, String fileName, String contentType, Instant createdAt) {
    }

    private final Map<String, Artefact> store = new ConcurrentHashMap<>();

    public String put(byte[] data, String fileName, String contentType) {
        sweep();
        String token = UUID.randomUUID().toString();
        store.put(token, new Artefact(data, fileName, contentType, Instant.now()));
        return token;
    }

    public Artefact get(String token) {
        sweep();
        return token == null ? null : store.get(token);
    }

    private void sweep() {
        Instant cutoff = Instant.now().minusSeconds(TTL_MINUTES * 60L);
        store.entrySet().removeIf(e -> e.getValue().createdAt().isBefore(cutoff));
    }

    public int size() {
        sweep();
        return store.size();
    }
}
