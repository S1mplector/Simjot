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
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.BoxLayout;
import javax.swing.BorderFactory;
import java.awt.Font;
import main.ui.theme.aero.AeroTheme;

final class SettingsUi {
    private SettingsUi() {}

    static JLabel label(String text) {
        JLabel l = new JLabel(text);
        l.setFont(AeroTheme.defaultFont());
        l.setForeground(AeroTheme.TEXT_PRIMARY);
        return l;
    }

    public static JPanel header(String title, String subtitle) {
        JLabel t = label(title);
        t.setFont(t.getFont().deriveFont(Font.BOLD, 23f));
        JLabel s = label(subtitle);
        s.setFont(s.getFont().deriveFont(12f));
        s.setForeground(new Color(86, 96, 112));
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.add(t);
        p.add(s);
        p.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
        return p;
    }

    static JPanel section(String title, String subtitle) {
        JPanel section = new JPanel(new BorderLayout(0, 12));
        section.setOpaque(true);
        section.setBackground(new Color(250, 251, 253));
        section.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(224, 229, 236)),
                BorderFactory.createEmptyBorder(14, 16, 16, 16)));
        section.setAlignmentX(JPanel.LEFT_ALIGNMENT);
        section.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));

        JLabel heading = label(title);
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 14f));
        JLabel detail = label(subtitle);
        detail.setFont(detail.getFont().deriveFont(11f));
        detail.setForeground(new Color(96, 105, 120));

        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.add(heading);
        header.add(detail);
        section.add(header, BorderLayout.NORTH);
        return section;
    }
}
