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
import java.awt.FlowLayout;
import java.awt.Font;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.border.EmptyBorder;

import main.core.AppInfo;
import main.ui.theme.aero.AeroTheme;

public class AboutSettingsPage extends JPanel implements SettingsPage {

    public AboutSettingsPage() {
        setLayout(new BorderLayout());
        setOpaque(true);
        setBackground(Color.WHITE);

        JPanel contentPanel = new JPanel();
        contentPanel.setLayout(new BoxLayout(contentPanel, BoxLayout.Y_AXIS));
        contentPanel.setOpaque(false);
        contentPanel.setBorder(new EmptyBorder(24, 24, 28, 24));

        // Title with version
        JPanel titlePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        titlePanel.setOpaque(false);

        JLabel titleLabel = new JLabel("About");
        titleLabel.setFont(AeroTheme.defaultFont().deriveFont(Font.BOLD, 23f));
        titleLabel.setForeground(AeroTheme.TEXT_PRIMARY);

        JLabel versionLabel = new JLabel(AppInfo.versionString());
        versionLabel.setFont(AeroTheme.defaultFont().deriveFont(Font.BOLD, 12f));
        versionLabel.setForeground(new Color(100, 100, 100));
        versionLabel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(220, 225, 232)),
                BorderFactory.createEmptyBorder(3, 8, 3, 8)));

        titlePanel.add(titleLabel);
        titlePanel.add(Box.createHorizontalStrut(10));
        titlePanel.add(versionLabel);

        contentPanel.add(titlePanel);

        contentPanel.add(Box.createVerticalStrut(18));

        // Version section
        JPanel versionPanel = createSectionPanel("Version Information");
        addInfoRow(versionPanel, "Application Version:", AppInfo.VERSION);
        addInfoRow(versionPanel, "Java Version:", System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")");
        addInfoRow(versionPanel, "Java Runtime:", System.getProperty("java.runtime.name") + " " + System.getProperty("java.runtime.version"));
        contentPanel.add(versionPanel);

        contentPanel.add(Box.createVerticalStrut(25));

        // What's New section
        JPanel whatsNewPanel = createSectionPanel("What's New in " + AppInfo.versionString());
        JTextArea whatsNewArea = new JTextArea(getWhatsNewText());
        whatsNewArea.setFont(AeroTheme.defaultFont().deriveFont(12f));
        whatsNewArea.setForeground(AeroTheme.TEXT_PRIMARY);
        whatsNewArea.setOpaque(false);
        whatsNewArea.setEditable(false);
        whatsNewArea.setWrapStyleWord(true);
        whatsNewArea.setLineWrap(true);
        whatsNewArea.setBorder(new EmptyBorder(10, 10, 10, 10));
        sectionBody(whatsNewPanel).add(whatsNewArea);
        contentPanel.add(whatsNewPanel);

        contentPanel.add(Box.createVerticalStrut(25));

        // Capabilities section
        JPanel capabilitiesPanel = createSectionPanel("Current Capabilities");
        JTextArea capabilitiesArea = new JTextArea(getCapabilitiesText());
        capabilitiesArea.setFont(AeroTheme.defaultFont().deriveFont(12f));
        capabilitiesArea.setForeground(AeroTheme.TEXT_PRIMARY);
        capabilitiesArea.setOpaque(false);
        capabilitiesArea.setEditable(false);
        capabilitiesArea.setWrapStyleWord(true);
        capabilitiesArea.setLineWrap(true);
        capabilitiesArea.setBorder(new EmptyBorder(10, 10, 10, 10));
        sectionBody(capabilitiesPanel).add(capabilitiesArea);
        contentPanel.add(capabilitiesPanel);

        contentPanel.add(Box.createVerticalStrut(25));

        // Developer section
        JPanel developerPanel = createSectionPanel("Developer Information");
        addInfoRow(developerPanel, "Created by:", AppInfo.AUTHOR);
        addInfoRow(developerPanel, "Development Status:", "Active");
        addInfoRow(developerPanel, "License:", AppInfo.LICENSE);
        contentPanel.add(developerPanel);

        contentPanel.add(Box.createVerticalStrut(25));

        // System info section
        JPanel systemPanel = createSectionPanel("System Information");
        addInfoRow(systemPanel, "Operating System:", System.getProperty("os.name") + " " + System.getProperty("os.version"));
        addInfoRow(systemPanel, "Architecture:", System.getProperty("os.arch"));
        long maxMem = Runtime.getRuntime().maxMemory() / (1024 * 1024);
        long totalMem = Runtime.getRuntime().totalMemory() / (1024 * 1024);
        addInfoRow(systemPanel, "Memory:", totalMem + " MB / " + maxMem + " MB max");
        addInfoRow(systemPanel, "Available Processors:", String.valueOf(Runtime.getRuntime().availableProcessors()));
        contentPanel.add(systemPanel);

        contentPanel.add(Box.createVerticalStrut(25));

        // Keyboard shortcuts section
        JPanel shortcutsPanel = createSectionPanel("Keyboard Shortcuts");
        JTextArea shortcutsArea = new JTextArea(getKeyboardShortcutsText());
        shortcutsArea.setFont(AeroTheme.defaultFont().deriveFont(12f));
        shortcutsArea.setForeground(AeroTheme.TEXT_PRIMARY);
        shortcutsArea.setOpaque(false);
        shortcutsArea.setEditable(false);
        shortcutsArea.setWrapStyleWord(true);
        shortcutsArea.setLineWrap(true);
        shortcutsArea.setBorder(new EmptyBorder(10, 10, 10, 10));
        sectionBody(shortcutsPanel).add(shortcutsArea);
        contentPanel.add(shortcutsPanel);

        contentPanel.add(Box.createVerticalStrut(25));

        add(contentPanel, BorderLayout.NORTH);
    }

    private JPanel createSectionPanel(String title) {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setOpaque(true);
        panel.setBackground(new Color(250, 251, 253));
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(224, 229, 236)),
                BorderFactory.createEmptyBorder(14, 16, 16, 16)));
        panel.setAlignmentX(LEFT_ALIGNMENT);
        panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));

        JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(AeroTheme.defaultFont().deriveFont(Font.BOLD, 14f));
        titleLabel.setForeground(AeroTheme.TEXT_PRIMARY);
        panel.add(titleLabel, BorderLayout.NORTH);

        JPanel contentPanel = new JPanel();
        contentPanel.setLayout(new BoxLayout(contentPanel, BoxLayout.Y_AXIS));
        contentPanel.setOpaque(false);
        panel.add(contentPanel, BorderLayout.CENTER);
        panel.putClientProperty("settings.section.body", contentPanel);

        return panel;
    }

    private JPanel sectionBody(JPanel section) {
        Object body = section.getClientProperty("settings.section.body");
        return body instanceof JPanel panel ? panel : section;
    }

    private void addInfoRow(JPanel parent, String label, String value) {
        JPanel rowPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 5));
        rowPanel.setOpaque(false);

        JLabel labelComp = new JLabel(label);
        labelComp.setFont(AeroTheme.defaultFont().deriveFont(Font.BOLD, 12f));
        labelComp.setForeground(AeroTheme.TEXT_PRIMARY);
        labelComp.setPreferredSize(new Dimension(120, 20));

        JLabel valueComp = new JLabel(value);
        valueComp.setFont(AeroTheme.defaultFont().deriveFont(12f));
        valueComp.setForeground(AeroTheme.TEXT_PRIMARY);

        rowPanel.add(labelComp);
        rowPanel.add(valueComp);

        sectionBody(parent).add(rowPanel);
    }

    private String getCapabilitiesText() {
        return """
            • Journal Management - Create and organize multiple journals with different types (Journal, Poetry)
            • Rich Text Editing - Full-featured editor with formatting, images, and styling options
            • Entry Management - Create, edit, and delete journal entries with automatic saving
            • Notebook Organization - Visual notebook manager with customizable covers and metadata
            • Drawing Integration - Built-in drawing canvas for sketches and artwork
            • Gallery View - Visual gallery to browse and manage journal entries
            • Mood Tracking - Mood selection and visualization for journal entries
            • Settings Management - Comprehensive settings for appearance, storage, and preferences
            • Data Persistence - Local storage with backup and restore capabilities
            • Modern UI - Aero-styled interface with smooth animations and transitions
            • Cross-platform - Runs on Windows, macOS, and Linux systems
            • Export Options - Export journals to various formats
            • Search & Filter - Find entries across all notebooks
            • Auto-save - Automatic saving to prevent data loss
            """;
    }

    private String getKeyboardShortcutsText() {
        String modifier = System.getProperty("os.name").toLowerCase().contains("mac") ? "⌘" : "Ctrl";
        return String.format("""
            Editor Shortcuts:
            • %s+S - Save current entry
            • %s+B - Bold text
            • %s+I - Italic text
            • %s+U - Underline text
            • %s+Z - Undo
            • %s+Shift+Z - Redo
            • %s+A - Select all
            • %s+C / %s+V - Copy / Paste
            
            Navigation:
            • Escape - Return to previous screen / Close dialog
            • F11 - Toggle fullscreen
            • %s+Shift+J - Quick capture (global)
            
            Formatting:
            • %s+1 to %s+6 - Heading levels
            • %s+L - Insert bullet list
            """, modifier, modifier, modifier, modifier, modifier, modifier, modifier, modifier, modifier, modifier, modifier, modifier, modifier);
    }

    private String getWhatsNewText() {
        return """
            Recent Features & Improvements:
            • Enhanced backup system with selective includes and verification
            • Improved Settings UI with icons and better organization
            • System information display in About page
            • Keyboard shortcuts documentation
            • Main menu animation toggle option
            • Low Power Mode for battery saving
            • Improved security with lock screen support
            • Rich text editing with math formula support
            • Template system for guided journaling
            """;
    }

    @Override
    public JComponent getComponent() {
        return this;
    }

    @Override
    public void apply() {
        // No settings to apply in About page
    }
}
