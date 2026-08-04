/*
 * SIMJOT - No Derivatives License
 * 
 * Copyright (c) 2024-2025 Ilgaz Mehmetoğlu.
 * 
 * See LICENSE for full terms.
 */

package main.infrastructure.io;

import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import main.infrastructure.ffi.NativeAccess;

/**
 * Background iCloud warm-up for seamless cross-Mac sync.
 * Now integrates with CloudSyncManager for advanced sync capabilities.
 */
public final class IcloudSyncService {
    private static final long WARMUP_COOLDOWN_MS = 15000L;
    private static final int PREFETCH_MAX_ITEMS = 4096;
    private static final int PREFETCH_MAX_DEPTH = 6;
    private static final int PREFETCH_QUERY_TIMEOUT_MS = 1200;
    private static final long CONFLICT_SCAN_COOLDOWN_MS = 60000L;
    private static final int CONFLICT_SCAN_LIMIT = 64;
    private static final int ENSURE_DOWNLOAD_TIMEOUT_MS = 1200;
    private static final int KEYFILE_TOUCH_LIMIT = 64 * 1024;
    private static final int KEYFILE_WAIT_SLEEP_MS = 150;
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private static final AtomicBoolean SYNC_MANAGER_STARTING = new AtomicBoolean(false);
    private static volatile long lastWarmupMs = 0L;
    private static volatile long lastConflictScanMs = 0L;
    private static volatile boolean syncManagerInitialized = false;
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "IcloudPrefetch");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static final ExecutorService SYNC_INIT_EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "CloudSync-Init");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    private IcloudSyncService() {}
    
    /**
     * Initialize the advanced cloud sync manager for the given root.
     * Should be called once during app startup.
     */
    public static void initializeSyncManager(File root) {
        if (root == null) return;
        if (!AppDirectories.isIcloudRoot(root)) return;
        if (syncManagerInitialized) return;
        
        CloudSyncManager manager = CloudSyncManager.getInstance();
        boolean lowPower = isLowPowerMode();
        manager.setLowPowerMode(lowPower);
        
        if (manager.initialize(root)) {
            syncManagerInitialized = true;
            IoLog.info("icloud-sync", "Advanced cloud sync manager initialized");
            // Early startup intentionally uses Java fallbacks. Once native
            // acceleration is ready, restore scoped access and prefetch data.
            try { AppDirectories.restoreMacScopedAccess(root); } catch (Throwable ignored) {}
            try { warmupRoot(root); } catch (Throwable ignored) {}
            
            // Add listener for conflict notifications
            manager.addListener(new CloudSyncManager.SyncListener() {
                @Override
                public void onConflictDetected(CloudSyncManager.ConflictInfo conflict) {
                    IoLog.warn("icloud-conflict", "Conflict detected: " + conflict.path, null);
                }
                
                @Override
                public void onSyncComplete(boolean success) {
                    if (success) {
                        IoLog.info("icloud-sync", "Sync completed successfully");
                    } else {
                        IoLog.warn("icloud-sync", "Sync completed with errors", null);
                    }
                }
            });
        }
    }

    /**
     * Initialize cloud watching without holding up Swing startup. Native watcher
     * registration can wait on File Provider when iCloud is busy, so it must not
     * run on the event-dispatch thread.
     */
    public static void initializeSyncManagerAsync(File root) {
        if (root == null || !AppDirectories.isIcloudRoot(root)) return;
        if (syncManagerInitialized) return;
        if (!SYNC_MANAGER_STARTING.compareAndSet(false, true)) return;

        SYNC_INIT_EXEC.execute(() -> {
            try {
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                while (!NativeAccess.isNativeReady() && System.nanoTime() < deadline) {
                    Thread.sleep(25);
                }
                if (!NativeAccess.isNativeReady()) {
                    IoLog.warn("icloud-sync", "Native sync initialization timed out; will retry later", null);
                    return;
                }
                initializeSyncManager(root);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Throwable t) {
                IoLog.warn("icloud-sync", "Background sync initialization failed: " + t.getMessage(), t);
            } finally {
                SYNC_MANAGER_STARTING.set(false);
            }
        });
    }
    
    /**
     * Shutdown the cloud sync manager. Call during app shutdown.
     */
    public static void shutdownSyncManager() {
        if (!syncManagerInitialized) return;
        CloudSyncManager.getInstance().shutdown();
        syncManagerInitialized = false;
    }
    
    /**
     * Check if the sync manager is initialized.
     */
    public static boolean isSyncManagerInitialized() {
        return syncManagerInitialized;
    }
    
    /**
     * Get the cloud sync manager instance.
     */
    public static CloudSyncManager getSyncManager() {
        return CloudSyncManager.getInstance();
    }
    
    /**
     * Trigger an immediate sync if the manager is initialized.
     */
    public static void triggerSync() {
        if (syncManagerInitialized) {
            CloudSyncManager.getInstance().triggerSync();
        }
    }
    
    /**
     * Get current sync state.
     */
    public static int getSyncState() {
        if (!syncManagerInitialized) return CloudSyncManager.STATE_IDLE;
        return CloudSyncManager.getInstance().getState();
    }
    
    /**
     * Get sync progress percentage.
     */
    public static float getSyncProgress() {
        if (!syncManagerInitialized) return 0f;
        return CloudSyncManager.getInstance().getProgressPercent();
    }
    
    /**
     * Get pending conflict count.
     */
    public static int getConflictCount() {
        if (!syncManagerInitialized) return 0;
        return CloudSyncManager.getInstance().getConflictCount();
    }
    
    /**
     * Get list of pending conflicts.
     */
    public static List<CloudSyncManager.ConflictInfo> getConflicts() {
        if (!syncManagerInitialized) return List.of();
        return CloudSyncManager.getInstance().getConflicts();
    }
    
    /**
     * Resolve all conflicts by keeping local versions.
     */
    public static int resolveAllConflictsKeepLocal() {
        if (!syncManagerInitialized) return 0;
        CloudSyncManager manager = CloudSyncManager.getInstance();
        List<CloudSyncManager.ConflictInfo> conflicts = manager.getConflicts();
        int resolved = 0;
        for (CloudSyncManager.ConflictInfo c : conflicts) {
            if (manager.resolveConflictKeepLocal(c.path)) {
                resolved++;
            }
        }
        return resolved;
    }
    
    /**
     * Queue a file for sync.
     */
    public static void queueFileSync(String path, boolean upload) {
        if (!syncManagerInitialized || path == null) return;
        CloudSyncManager manager = CloudSyncManager.getInstance();
        if (upload) {
            manager.queueUpload(path);
        } else {
            manager.queueDownload(path);
        }
    }
    
    /**
     * Get iCloud account status.
     */
    public static int getAccountStatus() {
        if (!syncManagerInitialized) return 0;
        return CloudSyncManager.getInstance().getAccountStatus();
    }
    
    /**
     * Check if connected to network.
     */
    public static boolean isConnected() {
        if (!syncManagerInitialized) return true;
        return CloudSyncManager.getInstance().isConnected();
    }
    
    /**
     * Get sync metrics: [avgLatency, successRate, totalBytesSynced]
     */
    public static Object[] getSyncMetrics() {
        if (!syncManagerInitialized) {
            return new Object[]{0L, 100f, 0L};
        }
        CloudSyncManager m = CloudSyncManager.getInstance();
        return new Object[]{
            m.getAvgLatency(),
            m.getSuccessRate(),
            m.getTotalBytesSynced()
        };
    }

    public static void warmupRoot(File root) {
        if (root == null) return;
        if (!AppDirectories.isIcloudRoot(root)) return;
        if (!NativeAccess.isAvailable()) return;

        long now = System.currentTimeMillis();
        if (now - lastWarmupMs < WARMUP_COOLDOWN_MS) return;
        if (!RUNNING.compareAndSet(false, true)) return;
        lastWarmupMs = now;
        boolean lowPower = isLowPowerMode();

        EXEC.execute(() -> {
            try {
                prefetchRoot(root, lowPower);
            } catch (Throwable t) {
                IoLog.warn("icloud-warmup", "Warmup failed: " + t.getMessage(), t);
            } finally {
                RUNNING.set(false);
            }
        });
    }

    private static void prefetchRoot(File root, boolean lowPower) {
        requestDownload(new File(root, "notebooks.json"));
        requestDownload(new File(new File(root, "settings"), "preferences.properties"));
        requestDownload(new File(new File(root, "mood"), MoodFile.MOODS_FILENAME));
        requestDownload(new File(new File(root, "mood"), MoodFile.LEGACY_FILENAME));
        requestDownload(new File(root, ".simjot_setup"));

        int notebookItems = lowPower ? 512 : PREFETCH_MAX_ITEMS;
        int notebookDepth = lowPower ? 3 : PREFETCH_MAX_DEPTH;
        int smallItems = lowPower ? 128 : 512;
        int smallDepth = lowPower ? 2 : 3;
        int conflictLimit = lowPower ? 16 : CONFLICT_SCAN_LIMIT;
        int conflictTimeout = lowPower ? 600 : PREFETCH_QUERY_TIMEOUT_MS;

        File notebooks = new File(root, "notebooks");
        if (notebooks.exists()) {
            prefetchDir(notebooks, notebookItems, notebookDepth);
        } else {
            prefetchDir(root, notebookItems, smallDepth);
        }

        prefetchDir(new File(root, "wallpapers"), smallItems, smallDepth);
        prefetchDir(new File(root, "fonts"), smallItems, smallDepth);

        scanConflicts(root, conflictLimit, conflictTimeout);
    }

    private static void requestDownload(File file) {
        if (file == null) return;
        String path = file.getAbsolutePath();
        int status = NativeAccess.getMacIcloudItemStatus(path);
        if ((status & NativeAccess.ICLOUD_ITEM_EXISTS) == 0) return;
        if ((status & NativeAccess.ICLOUD_ITEM_CONFLICT) != 0) {
            IoLog.warn("icloud-conflict", "Unresolved iCloud conflict: " + path, null);
        }
        if ((status & NativeAccess.ICLOUD_ITEM_DOWNLOADED) != 0) return;
        if ((status & NativeAccess.ICLOUD_ITEM_DOWNLOADING) != 0) return;
        NativeAccess.startMacIcloudDownload(path);
        NativeAccess.ensureMacIcloudDownloaded(path, ENSURE_DOWNLOAD_TIMEOUT_MS);
    }

    private static void prefetchDir(File dir, int maxItems, int maxDepth) {
        if (dir == null || !dir.exists() || !dir.isDirectory()) return;
        if (maxItems <= 0 || maxDepth <= 0) return;
        String path = dir.getAbsolutePath();
        int requested = NativeAccess.prefetchMacIcloudQuery(path, maxItems, PREFETCH_QUERY_TIMEOUT_MS);
        if (requested < 0) {
            NativeAccess.prefetchMacIcloudDir(path, maxItems, maxDepth);
        }
    }

    private static void scanConflicts(File root, int maxItems, int timeoutMs) {
        if (root == null) return;
        if (maxItems <= 0 || timeoutMs <= 0) return;
        long now = System.currentTimeMillis();
        if (now - lastConflictScanMs < CONFLICT_SCAN_COOLDOWN_MS) return;
        lastConflictScanMs = now;
        String raw = NativeAccess.listMacIcloudConflicts(root.getAbsolutePath(), maxItems, timeoutMs);
        if (raw == null || raw.isBlank()) return;
        String[] lines = raw.split("\n");
        if (lines.length == 0) return;
        IoLog.warn("icloud-conflicts", "Unresolved iCloud conflicts detected: " + lines.length, null);
        int limit = Math.min(lines.length, 5);
        for (int i = 0; i < limit; i++) {
            String line = lines[i];
            if (line != null && !line.isBlank()) {
                IoLog.warn("icloud-conflict", "Conflict: " + line, null);
            }
        }
    }

    private static boolean isLowPowerMode() {
        return NativeAccess.isMacLowPowerMode() || NativeAccess.isMacOnBattery();
    }

    public static void ensureKeyFilesAvailable(File root, int timeoutMs) {
        if (root == null) return;
        if (!AppDirectories.isIcloudRoot(root)) return;
        int timeout = Math.max(0, timeoutMs);
        long deadlineNanos = System.nanoTime() + java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(timeout);
        File[] keyFiles = new File[] {
            new File(root, "notebooks.json"),
            new File(new File(root, "settings"), "preferences.properties"),
            new File(new File(root, "mood"), MoodFile.MOODS_FILENAME),
            new File(new File(root, "mood"), MoodFile.LEGACY_FILENAME),
            new File(root, ".simjot_setup")
        };
        if (NativeAccess.isAvailable()) {
            for (File file : keyFiles) {
                if (file == null) continue;
                try { NativeAccess.startMacIcloudDownload(file.getAbsolutePath()); } catch (Throwable ignored) {}
                if (timeout > 0) {
                    long remainingNanos = deadlineNanos - System.nanoTime();
                    if (remainingNanos <= 0L) continue;
                    int remainingMs = (int) Math.max(1L,
                            java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(remainingNanos));
                    try { NativeAccess.ensureMacIcloudDownloaded(file.getAbsolutePath(), remainingMs); } catch (Throwable ignored) {}
                }
            }
            return;
        }

        for (File file : keyFiles) {
            touchFile(file, KEYFILE_TOUCH_LIMIT);
        }
        if (timeout == 0) return;
        long deadline = System.currentTimeMillis() + timeout;
        while (System.currentTimeMillis() < deadline) {
            if (allNonEmpty(keyFiles)) return;
            try { Thread.sleep(KEYFILE_WAIT_SLEEP_MS); } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private static void touchFile(File file, int maxBytes) {
        if (file == null || maxBytes <= 0) return;
        if (!file.exists() || !file.isFile()) return;
        int limit = Math.min(maxBytes, 64 * 1024);
        byte[] buffer = new byte[limit];
        int remaining = maxBytes;
        try (java.io.InputStream in = new java.io.BufferedInputStream(new java.io.FileInputStream(file))) {
            while (remaining > 0) {
                int read = in.read(buffer, 0, Math.min(buffer.length, remaining));
                if (read <= 0) break;
                remaining -= read;
            }
        } catch (java.io.IOException ignored) {}
    }

    private static boolean allNonEmpty(File[] files) {
        if (files == null || files.length == 0) return true;
        for (File file : files) {
            if (file == null) continue;
            if (file.exists() && file.isFile() && file.length() > 0) continue;
            return false;
        }
        return true;
    }
}
