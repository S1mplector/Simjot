/*
 * SIMJOT - No Derivatives License
 * 
 * Copyright (c) 2024-2025 Ilgaz Mehmetoğlu.
 * 
 * See LICENSE for full terms.
 */

package main.infrastructure.menubar;

import java.awt.AWTException;
import java.awt.Image;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.Window;
import java.awt.image.BaseMultiResolutionImage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import javax.swing.SwingUtilities;

import main.infrastructure.io.IoLog;
import main.ui.app.JournalApp;

/**
 * Menu bar service using Java's built-in SystemTray API.
 * Works reliably on macOS, Windows, and Linux.
 */
public final class MenuBarService {
    
    public static final int FORMAT_BOLD = 1;
    public static final int FORMAT_ITALIC = 2;
    public static final int FORMAT_UNDERLINE = 4;
    public static final int FORMAT_BULLET = 8;
    public static final int FORMAT_HEADER = 16;
    
    private static final MenuBarService INSTANCE = new MenuBarService();
    
    private final AtomicBoolean initialized = new AtomicBoolean(false);
    private final AtomicBoolean enabled = new AtomicBoolean(true);
    private final CopyOnWriteArrayList<BiConsumer<String, Integer>> entryListeners = new CopyOnWriteArrayList<>();
    
    private SystemTray tray;
    private TrayIcon trayIcon;
    private QuickEntryDialog quickEntryDialog;
    
    private MenuBarService() {}
    
    public static MenuBarService getInstance() {
        return INSTANCE;
    }
    
    public synchronized boolean initialize() {
        if (initialized.get()) return true;
        
        if (!SystemTray.isSupported()) {
            IoLog.warn("menubar", "SystemTray not supported on this platform", null);
            return false;
        }
        
        try {
            tray = SystemTray.getSystemTray();
            
            // Load tray icon
            Image image = loadTrayIcon();
            if (image == null) {
                IoLog.warn("menubar", "Failed to load tray icon", null);
                return false;
            }
            
            // Create popup menu
            PopupMenu popup = createPopupMenu();
            
            // Create tray icon
            trayIcon = new TrayIcon(image, "Simjot Quick Entry", popup);
            trayIcon.setImageAutoSize(true);
            
            // Double-click opens quick entry
            trayIcon.addActionListener(e -> showQuickEntryDialog());
            
            // Add to tray
            tray.add(trayIcon);
            
            initialized.set(true);
            IoLog.info("menubar", "Menu bar service initialized via SystemTray");
            return true;
            
        } catch (AWTException e) {
            IoLog.warn("menubar", "Failed to add tray icon: " + e.getMessage(), e);
            return false;
        } catch (Throwable t) {
            IoLog.warn("menubar", "Menu bar initialization failed: " + t.getMessage(), t);
            return false;
        }
    }
    
    private Image loadTrayIcon() {
        return new BaseMultiResolutionImage(
                createPenNibIcon(18),
                createPenNibIcon(36));
    }
    
    private Image createPenNibIcon(int size) {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g2 = img.createGraphics();
        
        g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
        g2.setRenderingHint(java.awt.RenderingHints.KEY_STROKE_CONTROL, java.awt.RenderingHints.VALUE_STROKE_PURE);

        float unit = size / 18.0f;
        java.awt.geom.Path2D.Float nib = new java.awt.geom.Path2D.Float();
        nib.moveTo(9.0f * unit, 1.2f * unit);
        nib.lineTo(15.2f * unit, 7.0f * unit);
        nib.lineTo(11.2f * unit, 14.2f * unit);
        nib.lineTo(9.0f * unit, 16.8f * unit);
        nib.lineTo(6.8f * unit, 14.2f * unit);
        nib.lineTo(2.8f * unit, 7.0f * unit);
        nib.closePath();

        g2.setColor(new java.awt.Color(245, 245, 245));
        g2.fill(nib);
        g2.setColor(new java.awt.Color(35, 35, 35));
        g2.setStroke(new java.awt.BasicStroke(1.15f * unit,
                java.awt.BasicStroke.CAP_ROUND,
                java.awt.BasicStroke.JOIN_ROUND));
        g2.draw(nib);

        float hole = 2.15f * unit;
        g2.fill(new java.awt.geom.Ellipse2D.Float(
                9.0f * unit - hole / 2.0f,
                7.2f * unit - hole / 2.0f,
                hole,
                hole));
        g2.draw(new java.awt.geom.Line2D.Float(
                9.0f * unit, 8.25f * unit,
                9.0f * unit, 15.0f * unit));

        g2.setColor(new java.awt.Color(245, 245, 245));
        g2.setStroke(new java.awt.BasicStroke(1.0f * unit,
                java.awt.BasicStroke.CAP_ROUND,
                java.awt.BasicStroke.JOIN_ROUND));
        g2.draw(new java.awt.geom.Line2D.Float(
                5.6f * unit, 5.7f * unit,
                9.0f * unit, 2.6f * unit));
        g2.draw(new java.awt.geom.Line2D.Float(
                12.4f * unit, 5.7f * unit,
                9.0f * unit, 2.6f * unit));

        g2.dispose();
        return img;
    }
    
    private PopupMenu createPopupMenu() {
        PopupMenu popup = new PopupMenu();
        
        MenuItem quickEntryItem = new MenuItem("Quick Entry...");
        quickEntryItem.addActionListener(e -> showQuickEntryDialog());
        popup.add(quickEntryItem);
        
        popup.addSeparator();
        
        MenuItem openSimjotItem = new MenuItem("Open Simjot");
        openSimjotItem.addActionListener(e -> bringAppToFront());
        popup.add(openSimjotItem);

        MenuItem homeItem = new MenuItem("Home");
        homeItem.addActionListener(e -> openCard(JournalApp.MAIN_MENU));
        popup.add(homeItem);

        MenuItem notebooksItem = new MenuItem("Notebooks");
        notebooksItem.addActionListener(e -> openCard(JournalApp.NOTEBOOK_MANAGER));
        popup.add(notebooksItem);

        MenuItem searchItem = new MenuItem("Search...");
        searchItem.addActionListener(e -> withJournalApp(JournalApp::showGlobalSearch));
        popup.add(searchItem);

        MenuItem settingsItem = new MenuItem("Settings...");
        settingsItem.addActionListener(e -> openCard(JournalApp.SETTINGS));
        popup.add(settingsItem);
        
        popup.addSeparator();
        
        MenuItem hideIconItem = new MenuItem("Hide Menu Bar Icon");
        hideIconItem.addActionListener(e -> shutdown());
        popup.add(hideIconItem);

        MenuItem quitItem = new MenuItem("Quit Simjot");
        quitItem.addActionListener(e -> withJournalApp(JournalApp::exitGracefully));
        popup.add(quitItem);
        
        return popup;
    }
    
    private void showQuickEntryDialog() {
        SwingUtilities.invokeLater(() -> {
            if (quickEntryDialog == null) {
                quickEntryDialog = new QuickEntryDialog();
            }
            quickEntryDialog.showDialog();
        });
    }
    
    private void bringAppToFront() {
        withJournalApp(app -> {});
    }

    private void openCard(String cardName) {
        withJournalApp(app -> app.switchCard(cardName));
    }

    private void withJournalApp(Consumer<JournalApp> action) {
        SwingUtilities.invokeLater(() -> {
            JournalApp app = findJournalApp();
            if (app == null) {
                IoLog.warn("menubar", "No active Simjot window was found", null);
                return;
            }
            if ((app.getExtendedState() & javax.swing.JFrame.ICONIFIED) != 0) {
                app.setExtendedState(javax.swing.JFrame.NORMAL);
            }
            app.setVisible(true);
            app.toFront();
            app.requestFocus();
            action.accept(app);
        });
    }

    private JournalApp findJournalApp() {
        for (Window window : Window.getWindows()) {
            if (window instanceof JournalApp app) {
                return app;
            }
        }
        return null;
    }
    
    public synchronized void shutdown() {
        if (!initialized.get()) return;
        
        if (tray != null && trayIcon != null) {
            tray.remove(trayIcon);
        }
        trayIcon = null;
        tray = null;
        
        initialized.set(false);
        IoLog.info("menubar", "Menu bar service shut down");
    }
    
    public boolean isInitialized() {
        return initialized.get();
    }
    
    public boolean isEnabled() {
        return enabled.get();
    }
    
    public void setEnabled(boolean e) {
        enabled.set(e);
        if (e && !initialized.get()) {
            initialize();
        } else if (!e && initialized.get()) {
            shutdown();
        }
    }
    
    public void showPanel() {
        showQuickEntryDialog();
    }
    
    public void hidePanel() {
        if (quickEntryDialog != null) {
            quickEntryDialog.hideDialog();
        }
    }
    
    public void togglePanel() {
        if (quickEntryDialog != null && quickEntryDialog.isVisible()) {
            hidePanel();
        } else {
            showPanel();
        }
    }
    
    public boolean isPanelVisible() {
        return quickEntryDialog != null && quickEntryDialog.isVisible();
    }
    
    public void setIcon(String symbolName) {
        // Not applicable for SystemTray - icon is fixed
    }
    
    public void setTooltip(String tooltip) {
        if (trayIcon != null && tooltip != null) {
            trayIcon.setToolTip(tooltip);
        }
    }
    
    public void setBadge(int count) {
        // SystemTray doesn't support badges natively
        // Could update tooltip to show count
        if (trayIcon != null) {
            if (count > 0) {
                trayIcon.setToolTip("Simjot Quick Entry (" + count + " pending)");
            } else {
                trayIcon.setToolTip("Simjot Quick Entry");
            }
        }
    }
    
    public String getPanelText() {
        if (quickEntryDialog != null) {
            return quickEntryDialog.getText();
        }
        return "";
    }
    
    public void setPanelText(String text) {
        if (quickEntryDialog != null && text != null) {
            quickEntryDialog.setText(text);
        }
    }
    
    public void clearPanel() {
        if (quickEntryDialog != null) {
            quickEntryDialog.clear();
        }
    }
    
    public void addEntryListener(BiConsumer<String, Integer> listener) {
        if (listener != null) {
            entryListeners.add(listener);
        }
    }
    
    public void removeEntryListener(BiConsumer<String, Integer> listener) {
        entryListeners.remove(listener);
    }
    
    void onEntrySubmitted(String text, int formatFlags) {
        if (text == null || text.isBlank()) return;
        
        IoLog.info("menubar", "Quick entry submitted: " + text.length() + " chars");
        
        for (BiConsumer<String, Integer> listener : entryListeners) {
            try {
                listener.accept(text, formatFlags);
            } catch (Throwable t) {
                IoLog.warn("menubar", "Entry listener error: " + t.getMessage(), t);
            }
        }
    }
}
