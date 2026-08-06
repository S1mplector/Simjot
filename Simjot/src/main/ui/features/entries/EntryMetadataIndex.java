/*
 * SIMJOT - No Derivatives License
 *
 * Copyright (c) 2024-2025 Ilgaz Mehmetoğlu.
 *
 * See LICENSE for full terms.
 */

package main.ui.features.entries;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import main.infrastructure.io.FileIO;

/** Durable, rebuildable metadata cache for one notebook folder. */
final class EntryMetadataIndex {
    static final String FILE_NAME = ".simjot-entry-index-v1";
    private static final int MAGIC = 0x534a4d49; // SJMI
    private static final int VERSION = 1;
    private static final int MAX_RECORDS = 250_000;
    private static final int MAX_FILE_BYTES = 128 * 1024 * 1024;
    private static final int MAX_STRING_BYTES = 1024 * 1024;
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "SimjotEntryMetadataIndexWriter");
        thread.setDaemon(true);
        return thread;
    });

    static final class Record {
        final String fileName;
        final long lastModified;
        final long length;
        final long sortTimestamp;
        final int wordCount;
        final int mood;
        final boolean encrypted;
        final boolean previewValid;
        final String title;
        final String snippet;

        Record(String fileName, long lastModified, long length, long sortTimestamp,
               int wordCount, int mood, boolean encrypted, boolean previewValid,
               String title, String snippet) {
            this.fileName = bounded(fileName, 1_024);
            this.lastModified = lastModified;
            this.length = length;
            this.sortTimestamp = sortTimestamp;
            this.wordCount = Math.max(0, wordCount);
            this.mood = mood;
            this.encrypted = encrypted;
            this.previewValid = previewValid;
            this.title = bounded(title, 16_384);
            // Never allow decrypted encrypted-entry content into the index.
            this.snippet = encrypted ? "Encrypted entry." : bounded(snippet, 8_192);
        }

        boolean isFresh(long modified, long size) {
            return lastModified == modified && length == size;
        }
    }

    private final Path indexPath;
    private final Map<String, Record> records = new HashMap<>();
    private long generation;
    private long persistedGeneration;

    private EntryMetadataIndex(Path indexPath) {
        this.indexPath = indexPath;
    }

    static EntryMetadataIndex open(File notebookFolder) {
        Path folder = notebookFolder == null ? null : notebookFolder.toPath();
        EntryMetadataIndex index = new EntryMetadataIndex(
                folder == null ? null : folder.resolve(FILE_NAME));
        index.load();
        return index;
    }

    synchronized Record findFresh(String fileName, long modified, long size) {
        Record record = records.get(fileName);
        return record != null && record.isFresh(modified, size) ? record : null;
    }

    synchronized void put(Record record) {
        if (record == null || record.fileName.isBlank()) return;
        Record previous = records.put(record.fileName, record);
        if (!same(previous, record)) generation++;
    }

    synchronized boolean retainFiles(Collection<String> fileNames) {
        Set<String> keep = fileNames == null ? Set.of() : new HashSet<>(fileNames);
        boolean changed = records.keySet().removeIf(name -> !keep.contains(name));
        if (changed) generation++;
        return changed;
    }

    synchronized int size() {
        return records.size();
    }

    void saveAsync() {
        Snapshot snapshot = snapshotIfDirty();
        if (snapshot == null) return;
        WRITER.execute(() -> persist(snapshot));
    }

    void saveNow() throws IOException {
        Snapshot snapshot;
        synchronized (this) {
            snapshot = new Snapshot(generation, new HashMap<>(records));
        }
        writeSnapshot(snapshot);
        synchronized (this) {
            persistedGeneration = Math.max(persistedGeneration, snapshot.generation);
        }
    }

    private synchronized Snapshot snapshotIfDirty() {
        if (indexPath == null || generation <= persistedGeneration) return null;
        // Claim this generation before enqueueing so repeated UI batches coalesce.
        persistedGeneration = generation;
        return new Snapshot(generation, new HashMap<>(records));
    }

    private void persist(Snapshot snapshot) {
        try {
            writeSnapshot(snapshot);
        } catch (IOException ex) {
            synchronized (this) {
                persistedGeneration = Math.min(persistedGeneration, snapshot.generation - 1L);
            }
            System.err.println("[EntryMetadataIndex] Save failed: " + ex.getMessage());
        }
    }

    private void writeSnapshot(Snapshot snapshot) throws IOException {
        if (indexPath == null) return;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(Math.max(256, snapshot.records.size() * 128));
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeInt(snapshot.records.size());
            for (Record record : snapshot.records.values()) {
                writeString(out, record.fileName);
                out.writeLong(record.lastModified);
                out.writeLong(record.length);
                out.writeLong(record.sortTimestamp);
                out.writeInt(record.wordCount);
                out.writeInt(record.mood);
                out.writeBoolean(record.encrypted);
                out.writeBoolean(record.previewValid);
                writeString(out, record.title);
                writeString(out, record.snippet);
            }
        }
        FileIO.atomicWrite(indexPath, bytes.toByteArray(), false, false);
    }

    private void load() {
        if (indexPath == null || !Files.isRegularFile(indexPath)) return;
        try {
            long bytes = Files.size(indexPath);
            if (bytes <= 0 || bytes > MAX_FILE_BYTES) throw new IOException("invalid index size");
            byte[] raw = Files.readAllBytes(indexPath);
            Map<String, Record> loaded = new HashMap<>();
            try (DataInputStream in = new DataInputStream(
                    new BufferedInputStream(new ByteArrayInputStream(raw)))) {
                if (in.readInt() != MAGIC) throw new IOException("invalid index magic");
                if (in.readInt() != VERSION) throw new IOException("unsupported index version");
                int count = in.readInt();
                if (count < 0 || count > MAX_RECORDS) throw new IOException("invalid record count");
                for (int i = 0; i < count; i++) {
                    String fileName = readString(in);
                    Record record = new Record(
                            fileName,
                            in.readLong(),
                            in.readLong(),
                            in.readLong(),
                            in.readInt(),
                            in.readInt(),
                            in.readBoolean(),
                            in.readBoolean(),
                            readString(in),
                            readString(in));
                    if (!fileName.isBlank()) loaded.put(fileName, record);
                }
                if (in.read() != -1) throw new IOException("trailing index data");
            }
            synchronized (this) {
                records.clear();
                records.putAll(loaded);
                generation = 0L;
                persistedGeneration = 0L;
            }
        } catch (EOFException ex) {
            quarantineCorruptIndex("truncated index");
        } catch (IOException | RuntimeException ex) {
            quarantineCorruptIndex(ex.getMessage());
        }
    }

    private void quarantineCorruptIndex(String reason) {
        synchronized (this) {
            records.clear();
            generation = 0L;
            persistedGeneration = 0L;
        }
        System.err.println("[EntryMetadataIndex] Ignoring corrupt index: " + reason);
    }

    private static boolean same(Record a, Record b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        return a.lastModified == b.lastModified
                && a.length == b.length
                && a.sortTimestamp == b.sortTimestamp
                && a.wordCount == b.wordCount
                && a.mood == b.mood
                && a.encrypted == b.encrypted
                && a.previewValid == b.previewValid
                && a.fileName.equals(b.fileName)
                && a.title.equals(b.title)
                && a.snippet.equals(b.snippet);
    }

    private static String bounded(String value, int maxChars) {
        if (value == null || value.isEmpty()) return "";
        return value.length() <= maxChars ? value : value.substring(0, maxChars);
    }

    private static void writeString(DataOutputStream out, String value) throws IOException {
        byte[] bytes = (value == null ? "" : value).getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static String readString(DataInputStream in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > MAX_STRING_BYTES) throw new IOException("invalid string length");
        byte[] bytes = in.readNBytes(length);
        if (bytes.length != length) throw new EOFException("truncated string");
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private record Snapshot(long generation, Map<String, Record> records) {}
}
