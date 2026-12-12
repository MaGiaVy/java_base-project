package com.zalolite.client;

import com.formdev.flatlaf.FlatLightLaf;
import com.zalolite.client.ui.EmojiAssets;
import com.zalolite.client.ui.LoginFrame;
import com.zalolite.client.ui.Theme;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Insets;

/**
 * Điểm khởi chạy (entry point) của ứng dụng desktop ZaloLite Client.
 * Thiết lập giao diện FlatLaf (bo góc, focus ring, màu chủ đạo rose–violet, thanh cuộn mảnh)
 * rồi mở màn hình đăng nhập {@link LoginFrame} trên luồng Swing EDT.
 */
public class ZaloApp {
    public static final Color BERRY_RED = Theme.PRIMARY_RED;

    public static void main(String[] args) {
        installLookAndFeel();
        // Khởi tạo cửa sổ LoginFrame trên luồng sự kiện Swing (EDT)
        SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true));
    }

    /**
     * Cài FlatLaf + bộ token giao diện dùng chung. Tách riêng để các công cụ preview/test
     * có thể dựng {@code MainFrame} hoặc dialog với đúng theme mà không mở màn hình đăng nhập.
     */
    public static void installLookAndFeel() {
        FlatLightLaf.setup();
        UIManager.put("Component.accentColor", Theme.PRIMARY_RED);
        UIManager.put("Component.focusColor", Theme.FOCUS_RING);
        UIManager.put("Component.focusWidth", 2);
        UIManager.put("Component.innerFocusWidth", 0);
        UIManager.put("Component.borderColor", Theme.BORDER_STRONG);
        UIManager.put("Component.disabledBorderColor", Theme.BORDER_PINK);
        UIManager.put("Component.focusedBorderColor", Theme.PRIMARY_PURPLE);
        UIManager.put("Component.arc", Theme.RADIUS_MD);
        UIManager.put("Button.arc", Theme.RADIUS_MD);
        UIManager.put("TextComponent.arc", Theme.RADIUS_MD);
        UIManager.put("TextComponent.selectionBackground", new Color(0xF8C8DC));
        UIManager.put("TextComponent.selectionForeground", Theme.TEXT_DARK);
        UIManager.put("TextField.margin", new Insets(7, 12, 7, 12));
        UIManager.put("PasswordField.margin", new Insets(7, 12, 7, 12));
        UIManager.put("TextField.placeholderForeground", Theme.TEXT_MUTED);
        UIManager.put("Button.disabledText", new Color(0x9A879F));
        UIManager.put("Panel.background", Theme.APP_BG);
        UIManager.put("Label.foreground", Theme.TEXT_DARK);
        UIManager.put("Label.font", Theme.uiFont(13.5f));
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollBar.width", 8);
        UIManager.put("ScrollBar.thumb", new Color(0xD9C7D5));
        UIManager.put("ScrollBar.hoverThumbColor", new Color(0xC7AFC3));
        UIManager.put("ScrollBar.track", Theme.APP_BG);
        UIManager.put("ToolTip.background", Theme.TEXT_DARK);
        UIManager.put("ToolTip.foreground", Color.WHITE);
        UIManager.put("ToolTip.border", javax.swing.BorderFactory.createEmptyBorder(6, 9, 6, 9));
        UIManager.put("ToolTip.font", Theme.emojiFont(12f));
        UIManager.put("OptionPane.background", Theme.APP_BG);
        UIManager.put("OptionPane.messageForeground", Theme.TEXT_DARK);
        UIManager.put("OptionPane.messageFont", Theme.emojiFont(13.5f));
        UIManager.put("List.selectionBackground", Theme.PRIMARY_SOFT);
        UIManager.put("List.selectionForeground", Theme.TEXT_DARK);
        UIManager.put("ComboBox.selectionBackground", Theme.PRIMARY_SOFT);
        UIManager.put("ComboBox.selectionForeground", Theme.TEXT_DARK);
        UIManager.put("MenuItem.selectionBackground", Theme.PRIMARY_SOFT);
        UIManager.put("MenuItem.selectionForeground", Theme.TEXT_DARK);
        UIManager.put("PopupMenu.background", Color.WHITE);
        UIManager.put("Separator.foreground", Theme.BORDER_PINK);
        UIManager.put("ProgressBar.foreground", Theme.PRIMARY_RED);
        UIManager.put("ProgressBar.background", Theme.PRIMARY_SOFT);
        UIManager.put("defaultFont", Theme.uiFont(13.5f));
        // Raster sẵn emoji SVG ngay khi mở app, trước cả login, để picker không khựng lần đầu.
        EmojiAssets.warmUpAsync();
    }
}
