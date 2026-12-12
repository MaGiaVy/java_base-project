package com.zalolite.client.ui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Hệ thống giao diện chung (Design System) cho toàn bộ Swing UI.
 *
 * <p>Bảng màu "Rose & Violet": hồng đỏ (rose) là màu thương hiệu, tím violet là màu nhấn.
 * Nền sáng ấm, chữ nâu mận đậm để đạt độ tương phản AA, focus ring rõ ràng cho bàn phím.</p>
 *
 * <p>Các component tùy biến: {@link RoundedPanel}, {@link GradientPanel}, {@link AvatarBadge},
 * {@link PillLabel}, {@link GradientButton}, {@link SoftButton}, {@link IconButton},
 * {@link FilterPill}, {@link FocusableRoundedPanel}.</p>
 */
public final class Theme {
    private Theme() {
    }

    // ===== Design tokens =====
    // Brand: rose + violet. Mọi màu chữ trên nền trắng đều đạt WCAG AA (>= 4.5:1).
    public static final Color PRIMARY_RED = new Color(0xD81B60);
    public static final Color PRIMARY_RED_DARK = new Color(0xAD1457);
    public static final Color PRIMARY_PURPLE = new Color(0x7C3AED);
    public static final Color PRIMARY_PURPLE_DARK = new Color(0x5B21B6);
    public static final Color BRAND_START = new Color(0xC2185B);
    public static final Color BRAND_END = new Color(0x6D28D9);
    public static final Color DANGER_RED = new Color(0xC81E3D);
    public static final Color ONLINE_GREEN = new Color(0x15803D);

    public static final Color RAIL_TOP = new Color(0x9F1239);
    public static final Color RAIL_BOTTOM = new Color(0x5B21B6);
    public static final Color RAIL_BG = RAIL_TOP;
    public static final Color RAIL_HOVER = new Color(255, 255, 255, 38);
    public static final Color RAIL_ACTIVE = new Color(255, 255, 255, 54);

    public static final Color APP_BG = new Color(0xFAF6F9);
    public static final Color SIDEBAR_BG = Color.WHITE;
    public static final Color SURFACE = Color.WHITE;
    public static final Color SURFACE_ALT = new Color(0xF7F1F5);
    public static final Color SURFACE_SUBTLE = new Color(0xF2EAF0);
    public static final Color CHAT_BG = new Color(0xF7F2F6);
    public static final Color BORDER_PINK = new Color(0xEADDE6);
    public static final Color BORDER_STRONG = new Color(0xDCC8D6);
    public static final Color ITEM_SELECTED = new Color(0xFCE7F1);
    public static final Color ITEM_HOVER = new Color(0xF9F1F6);

    public static final Color PRIMARY_SOFT = new Color(0xFCE7F0);
    public static final Color PURPLE_SOFT = new Color(0xF1EAFE);
    public static final Color SUCCESS_SOFT = new Color(0xE8F7EE);
    public static final Color DANGER_SOFT = new Color(0xFDECEF);
    public static final Color WARNING_SOFT = new Color(0xFFF7E6);

    public static final Color TEXT_DARK = new Color(0x2A162E);
    public static final Color TEXT_BODY = new Color(0x3D2A42);
    public static final Color TEXT_MUTED = new Color(0x6D5773);
    public static final Color TEXT_ON_BRAND = Color.WHITE;
    public static final Color FOCUS_RING = new Color(0x7C3AED);

    public static final Color BUBBLE_OTHER = Color.WHITE;
    public static final Color BUBBLE_MINE = new Color(0xFCE4EF);
    public static final Color BUBBLE_MINE_BORDER = new Color(0xF4C2D8);
    public static final Color BUBBLE_QUOTE_OTHER = new Color(0xF4EEF7);
    public static final Color BUBBLE_QUOTE_MINE = new Color(0xF8D7E6);

    // Spacing & radius tokens (dùng thống nhất giữa các màn hình).
    public static final int SPACE_1 = 4;
    public static final int SPACE_2 = 8;
    public static final int SPACE_3 = 12;
    public static final int SPACE_4 = 16;
    public static final int SPACE_5 = 20;
    public static final int SPACE_6 = 24;
    public static final int SPACE_8 = 32;
    public static final int RADIUS_SM = 8;
    public static final int RADIUS_MD = 12;
    public static final int RADIUS_LG = 16;
    public static final int RADIUS_XL = 24;
    public static final int CONTROL_HEIGHT = 40;
    public static final int INPUT_HEIGHT = 42;

    private static final Color[] AVATAR_PALETTE = {
            new Color(0xD81B60), new Color(0x7C3AED), new Color(0x0EA5E9),
            new Color(0xEA580C), new Color(0x0D9488), new Color(0x6366F1)
    };

    private static final String UI_FONT_FAMILY;
    private static final String ICON_FONT_FAMILY;

    static {
        Set<String> fonts = Arrays.stream(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()
        ).collect(Collectors.toSet());
        // Logical SansSerif là composite font: vừa giữ dấu tiếng Việt, vừa fallback emoji.
        UI_FONT_FAMILY = Font.SANS_SERIF;
        if (fonts.contains("Segoe UI Emoji")) {
            ICON_FONT_FAMILY = "Segoe UI Emoji";
        } else if (fonts.contains("Apple Color Emoji")) {
            ICON_FONT_FAMILY = "Apple Color Emoji";
        } else if (fonts.contains("Noto Color Emoji")) {
            ICON_FONT_FAMILY = "Noto Color Emoji";
        } else {
            ICON_FONT_FAMILY = Font.SANS_SERIF;
        }
    }

    private static final DateTimeFormatter FMT_TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter FMT_DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter FMT_FULL_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public static Font uiFont(float size) {
        return new Font(UI_FONT_FAMILY, Font.PLAIN, Math.round(size));
    }

    public static Font uiFont(int style, float size) {
        return new Font(UI_FONT_FAMILY, style, Math.round(size));
    }

    /** Font cho văn bản tiếng Việt có lẫn emoji (dùng composite SansSerif để không vỡ dấu tiếng Việt). */
    public static Font emojiFont(float size) {
        return new Font(UI_FONT_FAMILY, Font.PLAIN, Math.round(size));
    }

    public static Font emojiFont(int style, float size) {
        return new Font(UI_FONT_FAMILY, style, Math.round(size));
    }

    /** Font thuần emoji (chỉ dùng cho nút/biểu tượng không chứa chữ tiếng Việt như EmojiPicker). */
    public static Font iconFont(float size) {
        return new Font(ICON_FONT_FAMILY, Font.PLAIN, Math.round(size));
    }

    public static Color avatarColor(long id, boolean isGroup) {
        if (isGroup) return PRIMARY_PURPLE;
        int idx = (int) (Math.abs(id) % AVATAR_PALETTE.length);
        return AVATAR_PALETTE[idx];
    }

    public static String initials(String name) {
        if (name == null || name.isBlank()) return "?";
        // Lọc bỏ emoji/ký hiệu ở đầu tên (ví dụ "☁️ Cloud của tôi" -> lấy "CT" thay vì "□T")
        String cleaned = name.replaceAll("[^\\p{L}\\p{N}\\s]", " ").trim();
        if (cleaned.isEmpty()) return "?";
        String[] parts = cleaned.split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, 1).toUpperCase();
        }
        String first = parts[0].substring(0, 1).toUpperCase();
        String last = parts[parts.length - 1].substring(0, 1).toUpperCase();
        return first + last;
    }

    public static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** Cắt ngắn theo số codepoint, thêm "…" và không làm vỡ surrogate pair (emoji). */
    public static String truncate(String s, int maxCodePoints) {
        if (s == null || s.isEmpty() || maxCodePoints <= 0) return "";
        int count = s.codePointCount(0, s.length());
        if (count <= maxCodePoints) return s;
        int end = s.offsetByCodePoints(0, Math.max(1, maxCodePoints - 1));
        return s.substring(0, end).stripTrailing() + "…";
    }

    public static LocalDate dayOf(long epochMillis) {
        return Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate();
    }

    public static String formatClock(long epochMillis) {
        if (epochMillis <= 0) return "";
        return Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(FMT_TIME);
    }

    public static String formatShortTime(long epochMillis) {
        if (epochMillis <= 0) return "";
        var zdt = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault());
        LocalDate d = zdt.toLocalDate();
        LocalDate today = LocalDate.now();
        if (d.equals(today)) return zdt.format(FMT_TIME);
        if (d.equals(today.minusDays(1))) return "Hôm qua";
        return zdt.format(FMT_DAY_MONTH);
    }

    public static String formatDateDivider(long epochMillis) {
        LocalDate d = dayOf(epochMillis);
        LocalDate today = LocalDate.now();
        if (d.equals(today)) return "Hôm nay";
        if (d.equals(today.minusDays(1))) return "Hôm qua";
        return d.format(FMT_FULL_DATE);
    }

    // ===== Color utilities =====
    public static Color blend(Color a, Color b, double ratio) {
        double r = Math.max(0, Math.min(1, ratio));
        return new Color(
                (int) Math.round(a.getRed() * (1 - r) + b.getRed() * r),
                (int) Math.round(a.getGreen() * (1 - r) + b.getGreen() * r),
                (int) Math.round(a.getBlue() * (1 - r) + b.getBlue() * r),
                (int) Math.round(a.getAlpha() * (1 - r) + b.getAlpha() * r));
    }

    public static Color alpha(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), Math.max(0, Math.min(255, alpha)));
    }

    /** Độ tương phản WCAG giữa hai màu (dùng trong test/audit). */
    public static double contrastRatio(Color a, Color b) {
        double l1 = relativeLuminance(a);
        double l2 = relativeLuminance(b);
        double lighter = Math.max(l1, l2);
        double darker = Math.min(l1, l2);
        return (lighter + 0.05) / (darker + 0.05);
    }

    private static double relativeLuminance(Color color) {
        double r = channel(color.getRed() / 255.0);
        double g = channel(color.getGreen() / 255.0);
        double b = channel(color.getBlue() / 255.0);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double channel(double value) {
        return value <= 0.03928 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }

    // ===== Form & text helpers =====
    public static JLabel fieldLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(uiFont(Font.BOLD, 12.5f));
        l.setForeground(TEXT_DARK);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    public static JLabel hintLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(uiFont(11.5f));
        l.setForeground(TEXT_MUTED);
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    public static void styleInput(JTextField field) {
        field.setFont(uiFont(13.5f));
        field.setForeground(TEXT_DARK);
        field.setCaretColor(PRIMARY_RED);
        field.setBackground(Color.WHITE);
        field.putClientProperty("JComponent.roundRect", true);
        // BoxLayout canh cột theo alignmentX; field mặc định 0.5 sẽ lệch khỏi nhãn 0.0.
        field.setAlignmentX(Component.LEFT_ALIGNMENT);
        field.setPreferredSize(new Dimension(0, INPUT_HEIGHT));
        field.setMinimumSize(new Dimension(0, INPUT_HEIGHT));
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, INPUT_HEIGHT));
    }

    public static void stylePassword(JPasswordField field) {
        styleInput(field);
        field.putClientProperty("JPasswordField.showRevealButton", true);
    }

    public static void styleSearch(JTextField field) {
        styleInput(field);
        field.putClientProperty("JTextField.showClearButton", true);
        field.setPreferredSize(new Dimension(0, CONTROL_HEIGHT - 2));
        field.setMinimumSize(new Dimension(0, CONTROL_HEIGHT - 2));
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, CONTROL_HEIGHT - 2));
    }

    public static JPanel emptyState(String icon, String title, String body) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBorder(BorderFactory.createEmptyBorder(22, 16, 22, 16));

        JLabel iconLabel = new JLabel(icon);
        iconLabel.setFont(emojiFont(26f));
        iconLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(uiFont(Font.BOLD, 13.5f));
        titleLabel.setForeground(TEXT_DARK);
        titleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel bodyLabel = new JLabel("<html><div style='width:230px'>" + escapeHtml(body) + "</div></html>");
        bodyLabel.setFont(uiFont(12f));
        bodyLabel.setForeground(TEXT_MUTED);
        bodyLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        p.add(iconLabel);
        p.add(Box.createVerticalStrut(SPACE_2));
        p.add(titleLabel);
        p.add(Box.createVerticalStrut(SPACE_1));
        p.add(bodyLabel);
        return p;
    }

    // ===== Buttons =====
    public static JButton primaryButton(String text) {
        return new GradientButton(text);
    }

    public static JButton softButton(String text) {
        return new SoftButton(text);
    }

    public static JButton linkButton(String text) {
        return new LinkButton(text);
    }

    private static void paintFocusRing(Graphics2D g2, int w, int h, int arc, Color color) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setStroke(new BasicStroke(2f));
        g2.setColor(color);
        int inset = 2;
        g2.drawRoundRect(inset, inset, w - inset * 2 - 1, h - inset * 2 - 1, arc, arc);
    }

    /** Nút CTA chính: gradient rose → violet, hover sáng hơn, focus ring trắng rõ ràng. */
    public static class GradientButton extends JButton {
        private Color gradStart = BRAND_START;
        private Color gradEnd = BRAND_END;
        private final int arc;

        public GradientButton(String text) {
            super(text);
            this.arc = RADIUS_MD;
            setFont(uiFont(Font.BOLD, 13f));
            setForeground(TEXT_ON_BRAND);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(9, 18, 9, 18));
            setBackground(PRIMARY_RED);
            // Giữ gradient thương hiệu đầy đủ; caller có thể đổi setBackground để tạo biến thể đỏ/lá.
            gradStart = BRAND_START;
            gradEnd = BRAND_END;
        }

        @Override
        public void setBackground(Color bg) {
            super.setBackground(bg);
            if (bg != null) {
                gradStart = bg;
                gradEnd = blend(bg, Color.BLACK, 0.16);
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            Color start = gradStart;
            Color end = gradEnd;
            if (!isEnabled()) {
                start = blend(SURFACE_SUBTLE, Color.WHITE, 0.25);
                end = SURFACE_SUBTLE;
            } else if (getModel().isPressed()) {
                start = blend(start, Color.BLACK, 0.16);
                end = blend(end, Color.BLACK, 0.16);
            } else if (getModel().isRollover()) {
                start = blend(start, Color.WHITE, 0.08);
                end = blend(end, Color.WHITE, 0.08);
            }
            g2.setPaint(new GradientPaint(0, 0, start, w, h, end));
            g2.fillRoundRect(0, 0, w, h, arc, arc);
            if (hasFocus() && isEnabled()) {
                paintFocusRing(g2, w, h, arc, new Color(255, 255, 255, 235));
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Nút phụ: nền sáng, viền mảnh, focus ring tím; tôn trọng setBackground/setForeground của caller. */
    public static class SoftButton extends JButton {
        private final int arc;

        public SoftButton(String text) {
            super(text);
            this.arc = RADIUS_MD;
            setFont(uiFont(Font.BOLD, 12.5f));
            setForeground(TEXT_DARK);
            setBackground(SURFACE_ALT);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(7, 14, 7, 14));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            Color fill = getBackground() == null ? SURFACE_ALT : getBackground();
            if (!isEnabled()) {
                fill = blend(fill, APP_BG, 0.55);
            } else if (getModel().isPressed()) {
                fill = blend(fill, TEXT_DARK, 0.08);
            } else if (getModel().isRollover()) {
                fill = blend(fill, PRIMARY_RED, 0.05);
            }
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, w, h, arc, arc);
            g2.setColor(blend(BORDER_STRONG, fill, 0.35));
            g2.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
            if (hasFocus()) {
                paintFocusRing(g2, w, h, arc, PRIMARY_PURPLE);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Nút chỉ có icon/emoji: hover nền nhẹ, focus ring tím, kích thước 36×36. */
    public static class IconButton extends JButton {
        private final int arc = RADIUS_MD;

        public IconButton(String text, String tooltip) {
            super(text);
            setToolTipText(tooltip);
            getAccessibleContext().setAccessibleName(tooltip);
            setFont(emojiFont(16f));
            setForeground(TEXT_BODY);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
            Dimension d = new Dimension(36, 36);
            setPreferredSize(d);
            setMinimumSize(d);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            if (isEnabled() && (getModel().isRollover() || getModel().isPressed())) {
                g2.setColor(getModel().isPressed() ? ITEM_SELECTED : ITEM_HOVER);
                g2.fillRoundRect(0, 0, w, h, arc, arc);
            }
            if (hasFocus()) {
                paintFocusRing(g2, w, h, arc, PRIMARY_PURPLE);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Nút dạng link (Tạo tài khoản, Quên mật khẩu...) có focus ring nhẹ. */
    public static class LinkButton extends JButton {
        private Color linkColor = PRIMARY_RED;
        private Color linkHoverColor = PRIMARY_RED_DARK;

        public LinkButton(String text) {
            super(text);
            setFont(uiFont(Font.BOLD, 12.5f));
            setForeground(PRIMARY_RED);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
            getModel().addChangeListener(e ->
                    setForeground(getModel().isRollover() ? linkHoverColor : linkColor));
        }

        public void setLinkColors(Color base, Color hover) {
            this.linkColor = base;
            this.linkHoverColor = hover;
            setForeground(getModel().isRollover() ? hover : base);
        }

        @Override
        protected void paintComponent(Graphics g) {
            if (hasFocus()) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(alpha(PRIMARY_PURPLE, 55));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), RADIUS_SM, RADIUS_SM);
                g2.dispose();
            }
            super.paintComponent(g);
        }
    }

    /** Tab lọc dạng viên thuốc (Tất cả / Chưa đọc). */
    public static class FilterPill extends JButton {
        private boolean active;

        public FilterPill(String text, boolean active) {
            super(text);
            this.active = active;
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
            applyStyle();
        }

        public void setActive(boolean active) {
            this.active = active;
            applyStyle();
            repaint();
        }

        public boolean isActive() {
            return active;
        }

        private void applyStyle() {
            setFont(uiFont(active ? Font.BOLD : Font.PLAIN, 12.5f));
            setForeground(active ? PRIMARY_RED : TEXT_MUTED);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            if (active) {
                g2.setColor(PRIMARY_SOFT);
                g2.fillRoundRect(0, 0, w, h, h, h);
            } else if (getModel().isRollover()) {
                g2.setColor(ITEM_HOVER);
                g2.fillRoundRect(0, 0, w, h, h, h);
            }
            if (hasFocus()) {
                paintFocusRing(g2, w, h, h, PRIMARY_PURPLE);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Chạy tác vụ mạng ngoài EDT bằng SwingWorker và trả kết quả về EDT. */
    public static <T> void runAsync(Callable<T> task, Consumer<T> onOk, Consumer<String> onErr) {
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return task.call();
            }

            @Override
            protected void done() {
                try {
                    T res = get();
                    if (onOk != null) onOk.accept(res);
                } catch (Exception ex) {
                    Throwable c = ex.getCause() != null ? ex.getCause() : ex;
                    String msg = c.getMessage() != null ? c.getMessage() : "Lỗi kết nối máy chủ";
                    if (onErr != null) onErr.accept(msg);
                }
            }
        }.execute();
    }

    /** Panel nền bo tròn, hỗ trợ màu đơn hoặc gradient nhẹ và viền mềm. */
    public static class RoundedPanel extends JPanel {
        private final int arc;
        private Color bgStart;
        private Color bgEnd;
        private Color borderColor;

        public RoundedPanel(int arc, Color bg) {
            this(arc, bg, null, null);
        }

        public RoundedPanel(int arc, Color bgStart, Color bgEnd, Color borderColor) {
            this.arc = arc;
            this.bgStart = bgStart;
            this.bgEnd = bgEnd;
            this.borderColor = borderColor;
            setOpaque(false);
        }

        public void setFill(Color bg) {
            this.bgStart = bg;
            this.bgEnd = null;
            repaint();
        }

        public void setGradient(Color start, Color end) {
            this.bgStart = start;
            this.bgEnd = end;
            repaint();
        }

        public void setBorderColor(Color borderColor) {
            this.borderColor = borderColor;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            Shape shape = new RoundRectangle2D.Float(0, 0, w - 1, h - 1, arc, arc);
            if (bgStart != null) {
                if (bgEnd != null) {
                    g2.setPaint(new GradientPaint(0, 0, bgStart, w, h, bgEnd));
                } else {
                    g2.setColor(bgStart);
                }
                g2.fill(shape);
            }
            if (borderColor != null) {
                g2.setColor(borderColor);
                g2.draw(shape);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Panel có focus ring và thanh accent bên trái — dùng cho hàng hội thoại/bạn bè có thể chọn. */
    public static class FocusableRoundedPanel extends RoundedPanel {
        private Color accent;

        public FocusableRoundedPanel(int arc, Color bg, Color borderColor) {
            super(arc, bg, null, borderColor);
            setFocusable(true);
            addFocusListener(new FocusAdapter() {
                @Override
                public void focusGained(FocusEvent e) {
                    repaint();
                }

                @Override
                public void focusLost(FocusEvent e) {
                    repaint();
                }
            });
        }

        public void setAccent(Color accent) {
            this.accent = accent;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (accent != null) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(accent);
                g2.fillRoundRect(0, 12, 4, Math.max(8, getHeight() - 24), 4, 4);
                g2.dispose();
            }
            if (hasFocus()) {
                Graphics2D g2 = (Graphics2D) g.create();
                paintFocusRing(g2, getWidth(), getHeight(), RADIUS_MD, PRIMARY_PURPLE);
                g2.dispose();
            }
        }
    }

    /** Panel nền gradient (rail, hero đăng nhập...). */
    public static class GradientPanel extends JPanel {
        private Color start;
        private Color end;
        private final boolean vertical;

        public GradientPanel(Color start, Color end, boolean vertical) {
            this.start = start;
            this.end = end;
            this.vertical = vertical;
            setOpaque(true);
        }

        public void setGradient(Color start, Color end) {
            this.start = start;
            this.end = end;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            int w = getWidth();
            int h = getHeight();
            if (vertical) {
                g2.setPaint(new GradientPaint(0, 0, start, 0, h, end));
            } else {
                g2.setPaint(new GradientPaint(0, 0, start, w, h, end));
            }
            g2.fillRect(0, 0, w, h);
            g2.dispose();
        }
    }

    /** Avatar tròn có chữ viết tắt, viền trắng và chấm xanh online tuỳ chọn. */
    public static class AvatarBadge extends JComponent {
        private final int size;
        private String initials;
        private Color fill;
        private boolean online;
        private boolean showOnlineDot;

        public AvatarBadge(String name, int size, Color fill, boolean showOnlineDot, boolean online) {
            this.size = size;
            this.initials = initials(name);
            this.fill = fill;
            this.showOnlineDot = showOnlineDot;
            this.online = online;
            Dimension d = new Dimension(size, size);
            setPreferredSize(d);
            setMinimumSize(d);
            setMaximumSize(d);
            setOpaque(false);
        }

        public void setOnline(boolean online) {
            this.online = online;
            repaint();
        }

        public void setNameAndColor(String name, Color fill, boolean showOnlineDot, boolean online) {
            this.initials = initials(name);
            this.fill = fill;
            this.showOnlineDot = showOnlineDot;
            this.online = online;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            // Bóng mềm + gradient nhẹ để avatar không bị "phẳng".
            g2.setColor(new Color(42, 22, 46, 24));
            g2.fillOval(1, 2, size - 2, size - 2);
            g2.setPaint(new GradientPaint(0, 0, fill, size, size, blend(fill, Color.BLACK, 0.22)));
            g2.fillOval(1, 1, size - 3, size - 3);
            g2.setColor(new Color(255, 255, 255, 210));
            g2.setStroke(new BasicStroke(1.6f));
            g2.drawOval(2, 2, size - 5, size - 5);

            g2.setColor(Color.WHITE);
            g2.setFont(uiFont(Font.BOLD, Math.max(11f, size * 0.34f)));
            FontMetrics fm = g2.getFontMetrics();
            int tx = (size - fm.stringWidth(initials)) / 2;
            int ty = (size - fm.getHeight()) / 2 + fm.getAscent();
            g2.drawString(initials, tx, ty);

            if (showOnlineDot && online) {
                int dot = Math.max(9, size / 4);
                int dx = size - dot - 1;
                int dy = size - dot - 1;
                g2.setColor(Color.WHITE);
                g2.fillOval(dx - 2, dy - 2, dot + 4, dot + 4);
                g2.setColor(ONLINE_GREEN);
                g2.fillOval(dx, dy, dot, dot);
            }
            g2.dispose();
        }
    }

    /** Nhãn dạng viên thuốc bo tròn (TLS, P2P, unread badge, reaction...). */
    public static class PillLabel extends JLabel {
        private Color bg;

        public PillLabel(String text, Color bg, Color fg, float fontSize, boolean emoji) {
            super(text, SwingConstants.CENTER);
            this.bg = bg;
            setForeground(fg);
            setFont(emoji ? emojiFont(Font.BOLD, fontSize) : uiFont(Font.BOLD, fontSize));
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(2, 8, 2, 8));
        }

        public void setPillBg(Color bg) {
            this.bg = bg;
            repaint();
        }

        public void setPillFg(Color fg) {
            setForeground(fg);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(bg);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
