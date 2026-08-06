/*
 * SIMJOT - No Derivatives License
 *
 * Copyright (c) 2024-2025 Ilgaz Mehmetoğlu.
 *
 * See LICENSE for full terms.
 */

package main.ui.features.entries;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EntryMetadataIndexTest {
    @TempDir Path tempDir;

    @Test
    void roundTripsFreshMetadataAndPreview() throws Exception {
        EntryMetadataIndex index = EntryMetadataIndex.open(tempDir.toFile());
        index.put(record("entry.note", 100L, 42L, false, true, "Title", "Preview"));
        index.saveNow();

        EntryMetadataIndex restored = EntryMetadataIndex.open(tempDir.toFile());
        EntryMetadataIndex.Record record = restored.findFresh("entry.note", 100L, 42L);
        assertEquals(1, restored.size());
        assertEquals("Title", record.title);
        assertEquals("Preview", record.snippet);
        assertEquals(321, record.wordCount);
        assertEquals(72, record.mood);
        assertTrue(record.previewValid);
    }

    @Test
    void rejectsChangedFilesWithoutReadingTheirContents() throws Exception {
        EntryMetadataIndex index = EntryMetadataIndex.open(tempDir.toFile());
        index.put(record("entry.note", 100L, 42L, false, true, "Title", "Preview"));
        index.saveNow();

        EntryMetadataIndex restored = EntryMetadataIndex.open(tempDir.toFile());
        assertNull(restored.findFresh("entry.note", 101L, 42L));
        assertNull(restored.findFresh("entry.note", 100L, 43L));
    }

    @Test
    void prunesDeletedEntries() throws Exception {
        EntryMetadataIndex index = EntryMetadataIndex.open(tempDir.toFile());
        index.put(record("keep.note", 1L, 1L, false, false, "Keep", ""));
        index.put(record("remove.note", 2L, 2L, false, false, "Remove", ""));

        assertTrue(index.retainFiles(Set.of("keep.note")));
        assertFalse(index.retainFiles(Set.of("keep.note")));
        index.saveNow();

        EntryMetadataIndex restored = EntryMetadataIndex.open(tempDir.toFile());
        assertEquals(1, restored.size());
        assertNull(restored.findFresh("remove.note", 2L, 2L));
    }

    @Test
    void corruptIndexFallsBackToEmpty() throws Exception {
        Files.writeString(tempDir.resolve(EntryMetadataIndex.FILE_NAME), "not an index");
        EntryMetadataIndex restored = EntryMetadataIndex.open(tempDir.toFile());
        assertEquals(0, restored.size());
    }

    @Test
    void encryptedRecordsNeverPersistProvidedContent() throws Exception {
        EntryMetadataIndex index = EntryMetadataIndex.open(tempDir.toFile());
        index.put(record("secret.note", 100L, 42L, true, true, "Visible header", "private body"));
        index.saveNow();

        EntryMetadataIndex restored = EntryMetadataIndex.open(tempDir.toFile());
        EntryMetadataIndex.Record record = restored.findFresh("secret.note", 100L, 42L);
        assertEquals("Encrypted entry.", record.snippet);
    }

    private static EntryMetadataIndex.Record record(
            String name, long modified, long length, boolean encrypted,
            boolean previewValid, String title, String snippet) {
        return new EntryMetadataIndex.Record(
                name, modified, length, 1_700_000_000_000L,
                321, 72, encrypted, previewValid, title, snippet);
    }
}
