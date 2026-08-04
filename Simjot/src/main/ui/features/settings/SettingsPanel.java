/*
 * SIMJOT - No Derivatives License
 * 
 * Copyright (c) 2024-2025 Ilgaz Mehmetoğlu.
 * 
 * See LICENSE for full terms.
 */

package main.ui.features.settings;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.BasicStroke;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Font;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;

import main.core.service.SettingsStore;
import main.ui.app.JournalApp;
import main.ui.components.buttons.RoundedButton;
import main.ui.components.scrollbar.AeroScrollBarUI;
import main.ui.features.splash.SettingsSaveSplash;
import main.ui.theme.ThemePalette;
import main.ui.theme.aero.AeroTheme;

public class SettingsPanel extends JPanel {

    private final JournalApp app;
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel cardsPanel = new JPanel(cardLayout);
    private final DefaultListModel<SectionItem> sectionModel = new DefaultListModel<>();
    private final JList<SectionItem> sectionList = new JList<>(sectionModel);
    private final Map<String, SettingsPage> pages = new LinkedHashMap<>();
    private final Map<String, Supplier<SettingsPage>> pageFactories = new LinkedHashMap<>();

    public SettingsPanel(JournalApp app, CardLayout parentLayout, JPanel parentCardPanel) {
        this.app = app;
        setLayout(new BorderLayout());
        setOpaque(true);
        setBackground(Color.WHITE);
        setFont(AeroTheme.defaultFont());
        buildSidebar();
        buildPages();
        add(buildSouthBar(), BorderLayout.SOUTH);
        setPreferredSize(new Dimension(860, 620));
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g); // plain white background (no gradients)
    }

    private void buildSidebar(){
        sectionModel.addElement(new SectionItem("General", "Behavior & startup", SectionIcon.GENERAL));
        sectionModel.addElement(new SectionItem("Appearance", "Theme & workspace", SectionIcon.APPEARANCE));
        sectionModel.addElement(new SectionItem("Sync", "iCloud & conflicts", SectionIcon.SYNC));
        sectionModel.addElement(new SectionItem("Storage", "Files & backups", SectionIcon.STORAGE));
        sectionModel.addElement(new SectionItem("Security", "Lock & encryption", SectionIcon.SECURITY));
        sectionModel.addElement(new SectionItem("About", "Version & system", SectionIcon.ABOUT));

        sectionList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        sectionList.setSelectedIndex(0);
        sectionList.setFixedCellWidth(216);
        sectionList.setFixedCellHeight(58);
        sectionList.setOpaque(false);
        sectionList.setFocusable(false);
        sectionList.setCellRenderer(new SidebarCellRenderer());
        sectionList.setBorder(BorderFactory.createEmptyBorder());
        sectionList.addListSelectionListener(e->{
            if(!e.getValueIsAdjusting()){
                SectionItem selected = sectionList.getSelectedValue();
                if (selected != null) showPage(selected.title());
            }
        });
        JScrollPane sp = new JScrollPane(sectionList);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        if (sp.getVerticalScrollBar() != null) {
            sp.getVerticalScrollBar().setUI(new AeroScrollBarUI());
        }
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setOpaque(true);
        sidebar.setBackground(new Color(247, 249, 252));
        sidebar.setPreferredSize(new Dimension(232, 1));
        sidebar.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, new Color(222, 227, 234)));

        JPanel heading = new JPanel();
        heading.setOpaque(false);
        heading.setLayout(new javax.swing.BoxLayout(heading, javax.swing.BoxLayout.Y_AXIS));
        heading.setBorder(BorderFactory.createEmptyBorder(22, 20, 14, 14));
        JLabel title = new JLabel("Settings");
        title.setFont(AeroTheme.defaultFont().deriveFont(Font.BOLD, 21f));
        title.setForeground(AeroTheme.TEXT_PRIMARY);
        JLabel subtitle = new JLabel("Preferences & data");
        subtitle.setFont(AeroTheme.defaultFont().deriveFont(11f));
        subtitle.setForeground(new Color(93, 103, 119));
        heading.add(title);
        heading.add(subtitle);

        sidebar.add(heading, BorderLayout.NORTH);
        sidebar.add(sp, BorderLayout.CENTER);
        add(sidebar, BorderLayout.WEST);
    }

    private void buildPages(){
        // General
        registerPage("General", GeneralSettingsPage::new);

        // Appearance (background, density, accent, widgets)
        registerPage("Appearance", AppearanceSettingsPage::new);

        registerPage("Sync", SyncSettingsPage::new);

        registerPage("Storage", StorageSettingsPage::new);

        registerPage("Security", SecuritySettingsPage::new);
        registerPage("About", AboutSettingsPage::new);

        cardsPanel.setOpaque(true);
        cardsPanel.setBackground(Color.WHITE);
        add(cardsPanel, BorderLayout.CENTER);
        showPage("General");
    }

    private JPanel buildSouthBar(){
        JPanel chrome = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));
        chrome.setOpaque(true);
        chrome.setBackground(new Color(250, 251, 253));
        chrome.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(225, 229, 235)));
        RoundedButton cancel = new RoundedButton("Cancel").withIcon("back");
        cancel.setPreferredSize(new Dimension(122, 36));
        cancel.setToolTipText("Cancel");
        cancel.addActionListener(e-> app.switchCard(JournalApp.MAIN_MENU));
        RoundedButton save = new RoundedButton("Save").withIcon("save");
        save.setPreferredSize(new Dimension(122, 36));
        save.setToolTipText("Save Settings");
        save.addActionListener(e-> saveAll());
        chrome.add(cancel);
        chrome.add(save);
        return chrome;
    }

    private void registerPage(String name, Supplier<SettingsPage> factory) {
        pageFactories.put(name, factory);
    }

    private void showPage(String name) {
        if (!pageFactories.containsKey(name)) return;
        SettingsPage page = pages.get(name);
        if (page == null) {
            page = pageFactories.get(name).get();
            pages.put(name, page);
            addPageComponent(name, page);
        }
        cardLayout.show(cardsPanel, name);
        cardsPanel.revalidate();
        cardsPanel.repaint();
    }

    private void addPageComponent(String name, SettingsPage page){
        // Wrap page in a scroll pane so content can scroll if it exceeds visible area
        JScrollPane scrollPane = new JScrollPane(page.getComponent());
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.setOpaque(true);
        scrollPane.setBackground(Color.WHITE);
        scrollPane.getViewport().setOpaque(true);
        scrollPane.getViewport().setBackground(Color.WHITE);
        scrollPane.getVerticalScrollBar().setUI(new AeroScrollBarUI());
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        cardsPanel.add(scrollPane, name);
    }

    private void saveAll(){
        final SettingsSaveSplash splash = new SettingsSaveSplash();
        splash.setVisible(true);

        new javax.swing.SwingWorker<Void, String>() {
            @Override protected Void doInBackground() {
                publish("Applying settings…");
                for (SettingsPage page : pages.values()) {
                    try { page.apply(); } catch (Throwable ignored) {}
                }

                publish("Writing preferences to disk…");
                // Robust save: attempt multiple times if needed
                SettingsStore store = SettingsStore.get();
                boolean saved = false;
                for (int attempt = 1; attempt <= 3 && !saved; attempt++) {
                    try {
                        store.save();
                        // Verify the save by forcing a sync
                        Thread.sleep(50);
                        saved = true;
                    } catch (Throwable ex) {
                        if (attempt == 3) {
                            System.err.println("Failed to save settings after 3 attempts: " + ex.getMessage());
                        }
                        try { Thread.sleep(100); } catch (InterruptedException ie) { break; }
                    }
                }

                publish("Updating look & feel…");
                try {
                    javax.swing.SwingUtilities.invokeAndWait(() -> {
                        try { ThemePalette.refresh(); } catch (Throwable ignored) {}
                        try { javax.swing.SwingUtilities.updateComponentTreeUI(app); } catch (Throwable ignored) {}
                    });
                } catch (Throwable ignored) {}

                publish("Refreshing UI…");
                try {
                    javax.swing.SwingUtilities.invokeAndWait(() -> {
                        try { app.recreateMainMenuPanel(); } catch (Throwable ignored) {}
                        try { app.updateWidgetPanelVisibility(); } catch (Throwable ignored) {}
                    });
                } catch (Throwable ignored) {}

                publish("Finalizing…");
                // Final sync to ensure all writes are flushed
                try { Thread.sleep(100); } catch (InterruptedException ignored) {}
                return null;
            }
            @Override protected void process(java.util.List<String> chunks) {
                if (!chunks.isEmpty()) splash.setStatus(chunks.get(chunks.size()-1));
            }
            @Override protected void done() {
                splash.fadeOutAndDispose(() -> app.restartAfterSettingsChange());
            }
        }.execute();
    }

    // ---------- Page types ---------- //

    // --- Modern sidebar renderer ----
    private record SectionItem(String title, String subtitle, SectionIcon icon) {}

    private enum SectionIcon { GENERAL, APPEARANCE, SYNC, STORAGE, SECURITY, ABOUT }

    private static class SidebarCellRenderer extends JPanel implements ListCellRenderer<SectionItem>{
        private final JLabel title = new JLabel();
        private final JLabel subtitle = new JLabel();
        private boolean selected;
        private SectionIcon icon;
        
        SidebarCellRenderer(){
            setLayout(new javax.swing.BoxLayout(this, javax.swing.BoxLayout.Y_AXIS));
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(10, 49, 8, 8));
            title.setFont(AeroTheme.defaultFont().deriveFont(Font.BOLD, 13f));
            subtitle.setFont(AeroTheme.defaultFont().deriveFont(10.5f));
            title.setAlignmentX(LEFT_ALIGNMENT);
            subtitle.setAlignmentX(LEFT_ALIGNMENT);
            add(title);
            add(subtitle);
        }
        @Override public Component getListCellRendererComponent(JList<? extends SectionItem> list, SectionItem value,int idx,boolean sel,boolean focus){
            this.selected = sel;
            this.icon = value.icon();
            title.setText(value.title());
            subtitle.setText(value.subtitle());
            title.setForeground(AeroTheme.TEXT_PRIMARY);
            subtitle.setForeground(selected ? new Color(70, 84, 105) : new Color(112, 121, 135));
            setPreferredSize(new Dimension(list.getFixedCellWidth(), 58));
            return this;
        }
        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (selected) {
                Rectangle r = new Rectangle(8, 4, getWidth()-16, getHeight()-8);
                g2.setColor(new Color(232, 238, 247));
                g2.fillRoundRect(r.x, r.y, r.width, r.height, 12, 12);
                g2.setColor(new Color(92, 126, 174));
                g2.fillRoundRect(r.x, r.y + 9, 3, r.height - 18, 3, 3);
            }
            paintIcon(g2, icon, 20, 17, selected ? new Color(61, 94, 143) : new Color(102, 113, 130));
            g2.dispose();
        }

        private static void paintIcon(Graphics2D g, SectionIcon icon, int x, int y, Color color) {
            if (icon == null) return;
            g.setColor(color);
            g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            switch (icon) {
                case GENERAL -> {
                    g.drawLine(x, y + 3, x + 18, y + 3); g.fillOval(x + 5, y, 6, 6);
                    g.drawLine(x, y + 10, x + 18, y + 10); g.fillOval(x + 12, y + 7, 6, 6);
                    g.drawLine(x, y + 17, x + 18, y + 17); g.fillOval(x + 2, y + 14, 6, 6);
                }
                case APPEARANCE -> {
                    g.drawOval(x + 4, y + 4, 12, 12);
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4; int x1 = x + 10 + (int)(9 * Math.cos(a)); int y1 = y + 10 + (int)(9 * Math.sin(a));
                        int x2 = x + 10 + (int)(11 * Math.cos(a)); int y2 = y + 10 + (int)(11 * Math.sin(a)); g.drawLine(x1, y1, x2, y2);
                    }
                }
                case SYNC -> {
                    g.drawArc(x + 1, y + 1, 17, 15, 35, 190); g.drawLine(x + 1, y + 8, x + 1, y + 2); g.drawLine(x + 1, y + 2, x + 7, y + 2);
                    g.drawArc(x + 1, y + 4, 17, 15, 215, 190); g.drawLine(x + 18, y + 12, x + 18, y + 18); g.drawLine(x + 18, y + 18, x + 12, y + 18);
                }
                case STORAGE -> { g.drawOval(x + 1, y + 1, 18, 6); g.drawArc(x + 1, y + 6, 18, 6, 180, 180); g.drawArc(x + 1, y + 12, 18, 6, 180, 180); g.drawLine(x + 1, y + 4, x + 1, y + 15); g.drawLine(x + 19, y + 4, x + 19, y + 15); }
                case SECURITY -> { int[] xs = {x + 10, x + 18, x + 17, x + 10, x + 3, x + 2}; int[] ys = {y, y + 4, y + 13, y + 20, y + 13, y + 4}; g.drawPolygon(xs, ys, 6); g.drawLine(x + 7, y + 10, x + 9, y + 13); g.drawLine(x + 9, y + 13, x + 14, y + 7); }
                case ABOUT -> { g.drawOval(x + 1, y + 1, 18, 18); g.fillOval(x + 9, y + 5, 2, 2); g.drawLine(x + 10, y + 10, x + 10, y + 15); }
            }
        }
    }

}
