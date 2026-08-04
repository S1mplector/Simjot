/*
 * SIMJOT - No Derivatives License
 *
 * Copyright (c) 2024-2025 Ilgaz Mehmetoğlu.
 *
 * See LICENSE for full terms.
 */

package main.ui.features.settings;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.io.File;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;

import main.infrastructure.ffi.NativeAccess;
import main.infrastructure.io.AppDirectories;
import main.infrastructure.io.CloudSyncManager;
import main.infrastructure.io.FileIO;
import main.infrastructure.io.IcloudSyncService;
import main.ui.app.AppConfig;
import main.ui.app.AppLifecycle;
import main.ui.app.JournalApp;
import main.ui.components.buttons.RoundedButton;
import main.ui.components.toast.ToastOverlay;
import main.ui.dialog.confirmation.CustomConfirmDialog;
import main.ui.dialog.message.CustomMessageDialog;

/** iCloud location, health, controls, and conflict handling in one focused page. */
final class SyncSettingsPage extends JPanel implements SettingsPage {
    private static final Color SECONDARY = new Color(82, 92, 108);
    private static final Color OK = new Color(38, 126, 78);
    private static final Color WARNING = new Color(184, 101, 18);

    private final JLabel stateValue = valueLabel("Unavailable");
    private final JLabel networkValue = valueLabel("Unknown");
    private final JLabel conflictsValue = valueLabel("0");
    private final JLabel transferredValue = valueLabel("—");
    private final JLabel successValue = valueLabel("—");
    private final RoundedButton syncNowButton = new RoundedButton("Sync Now");
    private final RoundedButton resolveButton = new RoundedButton("Resolve Conflicts");
    private final Timer statusTimer;

    SyncSettingsPage() {
        setLayout(new BorderLayout());
        setOpaque(true);
        setBackground(Color.WHITE);

        JPanel content = new JPanel();
        content.setOpaque(true);
        content.setBackground(Color.WHITE);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBorder(BorderFactory.createEmptyBorder(24, 24, 28, 24));
        content.add(SettingsUi.header("Sync", "Keep your Simjot library current across your Macs"));
        content.add(Box.createVerticalStrut(8));
        content.add(buildLocationCard());
        content.add(Box.createVerticalStrut(14));
        content.add(buildStatusCard());
        content.add(Box.createVerticalStrut(14));
        content.add(buildConflictCard());

        JPanel pageRoot = new JPanel(new BorderLayout());
        pageRoot.setOpaque(true);
        pageRoot.setBackground(Color.WHITE);
        pageRoot.add(content, BorderLayout.NORTH);
        add(pageRoot, BorderLayout.CENTER);

        statusTimer = new Timer(2_000, e -> refreshStatus());
        statusTimer.setInitialDelay(100);
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) == 0) return;
            if (isShowing()) {
                refreshStatus();
                statusTimer.start();
            } else {
                statusTimer.stop();
            }
        });
        refreshStatus();
    }

    private JPanel buildLocationCard() {
        JPanel card = SettingsUi.section("iCloud Drive", "Where Simjot stores the library used for sync");
        JPanel body = verticalPanel();

        if (!AppLifecycle.isMacOS()) {
            body.add(messageLabel("iCloud sync is available on macOS."));
            card.add(body, BorderLayout.CENTER);
            return card;
        }

        File currentRoot = AppDirectories.getRoot();
        File icloudRoot = AppDirectories.suggestedIcloudRoot();
        boolean inIcloud = AppDirectories.isIcloudRoot(currentRoot);

        JLabel status = messageLabel(inIcloud
                ? "Connected. Your active Simjot library is stored in iCloud Drive."
                : icloudRoot == null
                        ? "iCloud Drive was not detected. Check your Apple ID and iCloud Drive settings."
                        : "Your library is local. Move a verified copy to iCloud Drive to enable sync.");
        status.setForeground(inIcloud ? OK : SECONDARY);
        body.add(status);
        body.add(Box.createVerticalStrut(8));

        JLabel path = new JLabel((inIcloud ? currentRoot : icloudRoot != null ? icloudRoot : currentRoot).getAbsolutePath());
        path.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        path.setForeground(new Color(94, 103, 118));
        path.setToolTipText(path.getText());
        body.add(path);

        if (icloudRoot != null && !inIcloud) {
            body.add(Box.createVerticalStrut(12));
            RoundedButton moveButton = new RoundedButton("Move to iCloud");
            moveButton.setToolTipText("Copy the current library and use iCloud after restart");
            moveButton.addActionListener(e -> startIcloudMigration(icloudRoot, moveButton));
            body.add(moveButton);
        }
        card.add(body, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildStatusCard() {
        JPanel card = SettingsUi.section("Sync health", "Live status updates while this page is open");
        JPanel body = new JPanel(new java.awt.GridLayout(1, 5, 10, 0));
        body.setOpaque(false);
        body.add(metric("State", stateValue));
        body.add(metric("Network", networkValue));
        body.add(metric("Conflicts", conflictsValue));
        body.add(metric("Transferred", transferredValue));
        body.add(metric("Success", successValue));
        card.add(body, BorderLayout.CENTER);

        JPanel actions = new JPanel();
        actions.setOpaque(false);
        actions.setLayout(new BoxLayout(actions, BoxLayout.X_AXIS));
        syncNowButton.addActionListener(e -> {
            IcloudSyncService.triggerSync();
            refreshStatus();
            ToastOverlay.info("Sync requested");
        });
        actions.add(syncNowButton);
        actions.add(Box.createHorizontalStrut(8));
        RoundedButton refreshButton = new RoundedButton("Refresh Status");
        refreshButton.addActionListener(e -> refreshStatus());
        actions.add(refreshButton);
        card.add(actions, BorderLayout.SOUTH);
        return card;
    }

    private JPanel buildConflictCard() {
        JPanel card = SettingsUi.section("Conflict handling", "Review duplicates before choosing which version to keep");
        JPanel body = verticalPanel();
        body.add(messageLabel("Resolve Conflicts keeps the version on this Mac. The cloud copy remains untouched when there is nothing to resolve."));
        body.add(Box.createVerticalStrut(10));
        resolveButton.addActionListener(e -> {
            int resolved = IcloudSyncService.resolveAllConflictsKeepLocal();
            refreshStatus();
            if (resolved > 0) {
                ToastOverlay.success("Resolved " + resolved + (resolved == 1 ? " conflict" : " conflicts"));
            } else {
                ToastOverlay.info("No conflicts to resolve");
            }
        });
        body.add(resolveButton);
        card.add(body, BorderLayout.CENTER);
        return card;
    }

    private void refreshStatus() {
        boolean activeLocation = AppLifecycle.isMacOS() && AppDirectories.isIcloudRoot(AppDirectories.getRoot());
        CloudSyncManager manager = CloudSyncManager.getInstance();
        boolean ready = activeLocation && manager.isInitialized();
        syncNowButton.setEnabled(ready);

        if (!activeLocation) {
            stateValue.setText(AppLifecycle.isMacOS() ? "Not connected" : "Unavailable");
            networkValue.setText("—");
            conflictsValue.setText("—");
            transferredValue.setText("—");
            successValue.setText("—");
            resolveButton.setEnabled(false);
            return;
        }
        if (!manager.isInitialized()) {
            stateValue.setText("Starting…");
            resolveButton.setEnabled(false);
            return;
        }

        stateValue.setText(switch (manager.getState()) {
            case CloudSyncManager.STATE_IDLE -> "Idle";
            case CloudSyncManager.STATE_SCANNING -> "Scanning…";
            case CloudSyncManager.STATE_SYNCING -> "Syncing…";
            case CloudSyncManager.STATE_RESOLVING -> "Resolving…";
            case CloudSyncManager.STATE_ERROR -> "Needs attention";
            default -> "Unknown";
        });
        networkValue.setText(switch (manager.getNetworkState()) {
            case CloudSyncManager.NETWORK_DISCONNECTED -> "Offline";
            case CloudSyncManager.NETWORK_WIFI -> "Wi-Fi";
            case CloudSyncManager.NETWORK_CELLULAR -> "Cellular";
            case CloudSyncManager.NETWORK_WIRED -> "Wired";
            default -> "Unknown";
        });

        int conflicts = manager.getConflictCount();
        conflictsValue.setText(Integer.toString(conflicts));
        conflictsValue.setForeground(conflicts > 0 ? WARNING : OK);
        resolveButton.setEnabled(conflicts > 0);
        transferredValue.setText(formatBytes(manager.getTotalBytesSynced()));
        successValue.setText(String.format("%.1f%%", manager.getSuccessRate()));
    }

    private void startIcloudMigration(File icloudRoot, RoundedButton button) {
        File currentRoot = AppDirectories.getRoot();
        if (AppDirectories.looksLikeSimjotRoot(icloudRoot)) {
            boolean switchNow = CustomConfirmDialog.confirm(this, "iCloud Sync",
                    "An iCloud Simjot library already exists. Switch to it on the next restart?");
            if (switchNow && AppConfig.saveRootFolder(icloudRoot)) {
                promptRestart("iCloud library selected. Restart to use it now?");
            } else if (switchNow) {
                CustomMessageDialog.display(this, "iCloud Sync", "Failed to update the data location.", true);
            }
            return;
        }

        boolean confirmed = CustomConfirmDialog.confirm(this, "Move to iCloud",
                "This copies your current Simjot library to iCloud Drive and keeps the local folder as a backup. Continue?");
        if (!confirmed) return;

        String originalText = button.getText();
        button.setEnabled(false);
        button.setText("Copying safely…");
        AtomicReference<Throwable> error = new AtomicReference<>();
        new SwingWorker<Boolean, Void>() {
            @Override protected Boolean doInBackground() {
                try {
                    Path source = currentRoot.toPath().toAbsolutePath().normalize();
                    Path destination = icloudRoot.toPath().toAbsolutePath().normalize();
                    if (source.equals(destination)) return true;
                    if (destination.startsWith(source)) {
                        throw new IllegalStateException("The iCloud location cannot be inside the current library.");
                    }
                    Files.createDirectories(destination);
                    if (!NativeAccess.verifyWritable(destination.toString())) {
                        throw new java.io.IOException("The iCloud folder is not writable.");
                    }
                    long bytesNeeded = directorySize(source);
                    if (bytesNeeded > 0) FileIO.ensureSpace(destination, bytesNeeded, "iCloud migration");
                    FileIO.copyDirectory(source, destination, true);
                    NativeAccess.setupInit(destination.toString());
                    if (!NativeAccess.isSetupComplete(destination.toString())) {
                        throw new java.io.IOException("The copied library could not be verified.");
                    }
                    return true;
                } catch (Throwable problem) {
                    error.set(problem);
                    return false;
                }
            }

            @Override protected void done() {
                button.setText(originalText);
                button.setEnabled(true);
                boolean copied = false;
                try { copied = get(); } catch (Throwable problem) { error.set(problem); }
                if (!copied) {
                    Throwable problem = error.get();
                    String detail = problem == null || problem.getMessage() == null ? "" : " " + problem.getMessage();
                    CustomMessageDialog.display(SyncSettingsPage.this, "iCloud Sync", "Migration failed." + detail, true);
                    return;
                }
                if (!AppConfig.saveRootFolder(icloudRoot)) {
                    CustomMessageDialog.display(SyncSettingsPage.this, "iCloud Sync",
                            "The copy completed, but Simjot could not update the data location.", true);
                    return;
                }
                promptRestart("The verified iCloud copy is ready. Restart and use it now?");
            }
        }.execute();
    }

    private void promptRestart(String message) {
        if (!CustomConfirmDialog.confirm(this, "Restart Required", message)) return;
        java.awt.Window window = SwingUtilities.getWindowAncestor(this);
        if (window instanceof JournalApp app) {
            app.restartAfterSettingsChange();
        } else {
            AppLifecycle.relaunch();
            System.exit(0);
        }
    }

    private static long directorySize(Path root) throws java.io.IOException {
        AtomicLong total = new AtomicLong();
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                total.addAndGet(attrs.size());
                return FileVisitResult.CONTINUE;
            }
        });
        return total.get();
    }

    private static JPanel metric(String label, JLabel value) {
        JPanel panel = verticalPanel();
        JLabel caption = new JLabel(label);
        caption.setFont(caption.getFont().deriveFont(Font.PLAIN, 10f));
        caption.setForeground(new Color(105, 113, 126));
        panel.add(caption);
        panel.add(Box.createVerticalStrut(2));
        panel.add(value);
        return panel;
    }

    private static JLabel valueLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 13f));
        label.setForeground(new Color(47, 57, 73));
        return label;
    }

    private static JLabel messageLabel(String text) {
        JLabel label = new JLabel("<html>" + text + "</html>");
        label.setFont(label.getFont().deriveFont(Font.PLAIN, 12f));
        label.setForeground(SECONDARY);
        return label;
    }

    private static JPanel verticalPanel() {
        JPanel panel = new JPanel();
        panel.setOpaque(false);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setAlignmentX(LEFT_ALIGNMENT);
        return panel;
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1_024) return bytes + " B";
        if (bytes < 1_048_576) return String.format("%.1f KB", bytes / 1_024.0);
        if (bytes < 1_073_741_824) return String.format("%.1f MB", bytes / 1_048_576.0);
        return String.format("%.2f GB", bytes / 1_073_741_824.0);
    }

    @Override public JComponent getComponent() { return this; }

    @Override public void apply() {
        // Sync operations are explicit and do not require a settings write.
    }
}
