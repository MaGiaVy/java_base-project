package com.zalolite.client.ui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Consumer;

/**
 * Popup chọn emoji đầy đủ màu sắc (Twemoji SVG, raster 3×), chia 4 nhóm.
 * Khi người dùng bấm vào một emoji, callback {@code onPick} chèn ký tự Unicode vào ô nhập tin nhắn.
 */
public class EmojiPicker extends JPopupMenu {
    public EmojiPicker(Consumer<String> onPick) {
        setBackground(Color.WHITE);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.BORDER_PINK, 1),
                BorderFactory.createEmptyBorder(6, 6, 6, 6)
        ));

        // Chỉ màn hình này dùng tab nên đặt màu UI mặc định theo thương hiệu là đủ.
        UIManager.put("TabbedPane.underlineColor", Theme.PRIMARY_RED);
        UIManager.put("TabbedPane.inactiveUnderlineColor", Theme.BORDER_PINK);
        UIManager.put("TabbedPane.selectedBackground", Theme.ITEM_SELECTED);
        UIManager.put("TabbedPane.hoverColor", Theme.SURFACE_SUBTLE);
        UIManager.put("TabbedPane.showTabSeparators", false);
        UIManager.put("TabbedPane.tabSelectionHeight", 2);
        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(Theme.uiFont(11f));
        tabs.setBackground(Color.WHITE);
        tabs.setFocusable(false);

        String[] tabEmojis = {"😀", "👍", "❤️", "🍓"};
        for (int i = 0; i < EmojiAssets.PICKER_CATEGORIES.length; i++) {
            ImageIcon tabIcon = EmojiAssets.icon(tabEmojis[i], 18);
            String title = tabIcon == null ? EmojiAssets.PICKER_CATEGORY_NAMES[i] : null;
            tabs.addTab(title, tabIcon, buildGrid(EmojiAssets.PICKER_CATEGORIES[i], onPick));
            tabs.setToolTipTextAt(i, EmojiAssets.PICKER_CATEGORY_NAMES[i]);
        }
        add(tabs);
    }

    private JPanel buildGrid(String[] emojis, Consumer<String> onPick) {
        JPanel grid = new JPanel(new GridLayout(6, 6, 4, 4));
        grid.setBackground(Color.WHITE);
        for (String emoji : emojis) {
            ImageIcon ic = EmojiAssets.icon(emoji, 24);
            JButton btn = ic != null ? new JButton(ic) : new JButton(emoji);
            if (ic == null) btn.setFont(Theme.iconFont(18f));
            btn.setFocusPainted(false);
            btn.setBorderPainted(false);
            btn.setContentAreaFilled(false);
            btn.setOpaque(true);
            btn.setBackground(Color.WHITE);
            btn.setPreferredSize(new Dimension(38, 36));
            btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            btn.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    btn.setBackground(Theme.ITEM_SELECTED);
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    btn.setBackground(Color.WHITE);
                }
            });
            btn.addActionListener(e -> {
                onPick.accept(emoji);
                setVisible(false);
            });
            grid.add(btn);
        }
        return grid;
    }
}
