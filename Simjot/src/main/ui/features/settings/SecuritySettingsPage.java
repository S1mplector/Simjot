/*
 * SIMJOT - No Derivatives License
 * 
 * Copyright (c) 2024-2025 Ilgaz Mehmetoğlu.
 * 
 * See LICENSE for full terms.
 */

package main.ui.features.settings;

import java.awt.Color;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;

import main.core.security.EncryptionManager;
import main.core.service.SettingsStore;
import main.ui.components.buttons.IconMenuButton;
import main.ui.components.checkbox.ModernCheckBoxUI;
import main.ui.components.spinner.ModernSpinnerUI;
import main.ui.dialog.confirmation.CustomConfirmDialog;

public class SecuritySettingsPage implements SettingsPage {
    private final JPanel root = new JPanel(new BorderLayout());

    private final JCheckBox enableLock = new JCheckBox("Enable App Lock");
    private final JCheckBox requireOnStart = new JCheckBox("Require password on startup");
    private final JSpinner timeoutMinutes = new JSpinner(new SpinnerNumberModel(0, 0, 240, 1));
    private final JCheckBox enableEncryption = new JCheckBox("Enable encryption for entries, poems, and backups");
    private final JLabel encryptionStatus = new JLabel();
    private final IconMenuButton setEncryptionPw = new IconMenuButton("Set", "set_password");

    public SecuritySettingsPage() {
        root.setOpaque(true);
        root.setBackground(Color.WHITE);

        JPanel content = new JPanel();
        content.setOpaque(true);
        content.setBackground(Color.WHITE);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBorder(BorderFactory.createEmptyBorder(24, 24, 28, 24));
        content.add(SettingsUi.header("Security", "Control access to Simjot and protect private writing"));
        content.add(Box.createVerticalStrut(8));

        JPanel lockCard = SettingsUi.section("App Lock", "Require a password when Simjot starts or has been idle");
        JPanel lockBody = new JPanel();
        lockBody.setOpaque(false);
        lockBody.setLayout(new BoxLayout(lockBody, BoxLayout.Y_AXIS));

        // Checkboxes with Aero UI
        enableLock.setUI(new ModernCheckBoxUI());
        enableLock.setBackground(new Color(0,0,0,0));
        lockBody.add(enableLock);
        lockBody.add(Box.createVerticalStrut(5));

        requireOnStart.setUI(new ModernCheckBoxUI());
        requireOnStart.setBackground(new Color(0,0,0,0));
        lockBody.add(requireOnStart);
        lockBody.add(Box.createVerticalStrut(8));

        // Spinner with Aero UI
        timeoutMinutes.setUI(new ModernSpinnerUI());
        timeoutMinutes.setPreferredSize(new Dimension(72, 26));
        try {
            JSpinner.NumberEditor ed = (JSpinner.NumberEditor) timeoutMinutes.getEditor();
            JFormattedTextField tf = ed.getTextField();
            tf.setOpaque(false);
            tf.setBackground(Color.WHITE);
            tf.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));
            tf.setForeground(Color.DARK_GRAY);
        } catch (Throwable ignored) {}

        JPanel timeoutRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        timeoutRow.setOpaque(false);
        timeoutRow.add(SettingsUi.label("Auto-lock after"));
        timeoutRow.add(timeoutMinutes);
        timeoutRow.add(SettingsUi.label("minutes of inactivity"));
        lockBody.add(timeoutRow);

        // Buttons row
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        IconMenuButton setPw = new IconMenuButton("Set", "set_password");
        setPw.setToolTipText("Set / Change Password…");
        setPw.addActionListener(e -> openSetPasswordDialog());
        buttons.add(setPw);
        lockBody.add(Box.createVerticalStrut(10));
        lockBody.add(buttons);
        lockCard.add(lockBody, BorderLayout.CENTER);
        content.add(lockCard);
        content.add(Box.createVerticalStrut(14));

        // Encryption section
        JPanel encryptionCard = SettingsUi.section("Encryption", "Protect entries, poems, and backups with a separate password");
        JPanel encryptionBody = new JPanel();
        encryptionBody.setOpaque(false);
        encryptionBody.setLayout(new BoxLayout(encryptionBody, BoxLayout.Y_AXIS));

        enableEncryption.setUI(new ModernCheckBoxUI());
        enableEncryption.setBackground(new Color(0,0,0,0));
        encryptionBody.add(enableEncryption);
        encryptionBody.add(Box.createVerticalStrut(5));

        encryptionStatus.setForeground(new Color(0,0,0,120));
        encryptionStatus.setFont(encryptionStatus.getFont().deriveFont(11f));
        encryptionBody.add(encryptionStatus);

        JPanel encButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        encButtons.setOpaque(false);
        setEncryptionPw.setToolTipText("Set / Change Encryption Password…");
        setEncryptionPw.addActionListener(e -> openSetEncryptionPasswordDialog());
        encButtons.add(setEncryptionPw);
        encryptionBody.add(Box.createVerticalStrut(10));
        encryptionBody.add(encButtons);
        encryptionCard.add(encryptionBody, BorderLayout.CENTER);
        content.add(encryptionCard);

        JPanel pageRoot = new JPanel(new BorderLayout());
        pageRoot.setOpaque(true);
        pageRoot.setBackground(Color.WHITE);
        pageRoot.add(content, BorderLayout.NORTH);
        root.add(pageRoot, BorderLayout.CENTER);

        enableEncryption.addActionListener(e -> onToggleEncryption());

        load();
    }

    private void load() {
        SettingsStore s = SettingsStore.get();
        enableLock.setSelected(s.isLockEnabled());
        requireOnStart.setSelected(s.isLockRequireOnStart());
        int sec = s.getLockTimeoutSec();
        int min = Math.max(0, sec / 60);
        timeoutMinutes.setValue(min);
        enableEncryption.setSelected(s.isEncryptionEnabled());
        updateEncryptionStatus();
    }

    private void openSetPasswordDialog(){
        java.awt.Window w = SwingUtilities.getWindowAncestor(root);
        java.awt.Frame owner = (w instanceof java.awt.Frame) ? (java.awt.Frame) w : null;
        new main.ui.dialog.security.SetPasswordDialog(owner).setVisible(true);
    }

    private void openSetEncryptionPasswordDialog() {
        java.awt.Window w = SwingUtilities.getWindowAncestor(root);
        java.awt.Frame owner = (w instanceof java.awt.Frame) ? (java.awt.Frame) w : null;
        new main.ui.dialog.security.SetEncryptionPasswordDialog(owner).setVisible(true);
        updateEncryptionStatus();
    }

    private void onToggleEncryption() {
        SettingsStore s = SettingsStore.get();
        if (enableEncryption.isSelected()) {
            if (!EncryptionManager.hasPasswordSet()) {
                openSetEncryptionPasswordDialog();
                if (!EncryptionManager.hasPasswordSet()) {
                    enableEncryption.setSelected(false);
                    return;
                }
            }
        } else {
            boolean ok = CustomConfirmDialog.confirm(root, "Disable Encryption",
                    "Encrypted entries will remain encrypted and require the password to open. Continue?");
            if (!ok) {
                enableEncryption.setSelected(true);
                return;
            }
            EncryptionManager.clearSessionPassword();
        }
        s.setEncryptionEnabled(enableEncryption.isSelected());
        s.save();
        updateEncryptionStatus();
    }

    private void updateEncryptionStatus() {
        if (EncryptionManager.hasPasswordSet()) {
            encryptionStatus.setText("Encryption password set.");
        } else {
            encryptionStatus.setText("No encryption password set.");
        }
    }

    @Override
    public JComponent getComponent() { return root; }

    @Override
    public void apply() {
        SettingsStore s = SettingsStore.get();
        s.setLockEnabled(enableLock.isSelected());
        s.setLockRequireOnStart(requireOnStart.isSelected());
        int min = (Integer) timeoutMinutes.getValue();
        int sec = Math.max(0, min) * 60;
        s.setLockTimeoutSec(sec);
        // Password is managed via dialog; nothing to do here
        if (enableEncryption.isSelected() && !EncryptionManager.hasPasswordSet()) {
            enableEncryption.setSelected(false);
        }
        s.setEncryptionEnabled(enableEncryption.isSelected());
    }
}
