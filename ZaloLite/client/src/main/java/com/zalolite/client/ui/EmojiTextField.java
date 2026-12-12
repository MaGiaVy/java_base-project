package com.zalolite.client.ui;

import javax.swing.*;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultEditorKit;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;

/**
 * Ô nhập tin một dòng dùng {@link JTextPane} thay vì {@code JTextField} để emoji được vẽ
 * bằng icon Twemoji màu (cùng bộ ảnh với bong bóng tin nhắn), không còn glyph đen trắng.
 * Văn bản vẫn lưu đúng ký tự Unicode nên gửi/nháp/@mention giữ nguyên độ dài và vị trí caret.
 */
public class EmojiTextField extends JTextPane {
    private static final float FONT_SIZE = 14f;

    private String placeholder = "";
    private ActionListener actionListener;
    private int iconSeq;
    private boolean scrollPending;

    public EmojiTextField() {
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder());
        setMargin(new Insets(8, 14, 8, 14));
        setFont(Theme.uiFont(FONT_SIZE));
        setForeground(Theme.TEXT_DARK);
        setCaretColor(Theme.PRIMARY_RED);
        getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "send-message");
        getActionMap().put("send-message", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (actionListener != null) actionListener.actionPerformed(e);
            }
        });
        // Chỉ chặn Backspace/Delete khi caret đứng ngay cạnh emoji (surrogate / U+FE0F);
        // ký tự thường và bộ gõ IME tiếng Việt đi qua action mặc định của Swing để không vỡ dấu.
        Action defaultDeletePrev = getActionMap().get(DefaultEditorKit.deletePrevCharAction);
        Action defaultDeleteNext = getActionMap().get(DefaultEditorKit.deleteNextCharAction);
        getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_BACK_SPACE, 0), "emoji-delete-prev");
        getActionMap().put("emoji-delete-prev", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (!deleteEmojiIfAdjacent(false) && defaultDeletePrev != null) {
                    defaultDeletePrev.actionPerformed(e);
                }
            }
        });
        getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "emoji-delete-next");
        getActionMap().put("emoji-delete-next", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (!deleteEmojiIfAdjacent(true) && defaultDeleteNext != null) {
                    defaultDeleteNext.actionPerformed(e);
                }
            }
        });
        // Trì hoãn scroll theo caret sang lượt EDT kế tiếp: gọi modelToView2D() đồng bộ ngay trong
        // insertUpdate() sẽ ép TextLayoutStrategy layout trước khi sync() cập nhật LineBreakMeasurer -> lặp vô hạn!
        addCaretListener(e -> {
            if (scrollPending) return;
            scrollPending = true;
            SwingUtilities.invokeLater(() -> {
                scrollPending = false;
                if (!isDisplayable()) return;
                try {
                    java.awt.geom.Rectangle2D r = modelToView2D(getCaretPosition());
                    if (r == null) return;
                    scrollRectToVisible(new Rectangle((int) r.getX(), 0, (int) r.getWidth() + 4, getHeight()));
                } catch (BadLocationException ignored) {
                }
            });
        });
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        // Luôn trả false để giữ ô nhập 1 dòng cuộn ngang mượt, tránh gọi lại getUI().getPreferredSize() đệ quy.
        return false;
    }

    @Override
    public Dimension getPreferredSize() {
        Dimension d = super.getPreferredSize();
        Container parent = getParent();
        if (parent instanceof JViewport) {
            // Đảm bảo ô nhập luôn rộng ít nhất bằng viewport khi rỗng/ngắn để click vào đâu cũng focus được.
            d.width = Math.max(d.width, parent.getWidth());
        }
        return d;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return true;
    }

    public void setPlaceholder(String text) {
        this.placeholder = text == null ? "" : text;
        repaint();
    }

    public void addActionListener(ActionListener listener) {
        this.actionListener = listener;
    }

    /** Thay nội dung, tự chuyển emoji Unicode thành icon màu. */
    public void setPlainText(String text) {
        EmojiAssets.insertRichText(this, text == null ? "" : text, Theme.TEXT_DARK, FONT_SIZE);
        setCaretPosition(getDocument().getLength());
    }

    @Override
    public void replaceSelection(String content) {
        if (content == null || content.isEmpty()) {
            super.replaceSelection(content);
            return;
        }
        // Ô nhập một dòng: dán văn bản nhiều dòng thì gộp thành khoảng trắng như JTextField.
        content = content.replace('\r', ' ').replace('\n', ' ');
        // Gõ/dán thẳng emoji cũng phải thành icon màu, không để lẫn glyph đen trắng.
        if (EmojiAssets.hasEmoji(content)) {
            int start = Math.min(getSelectionStart(), getSelectionEnd());
            int end = Math.max(getSelectionStart(), getSelectionEnd());
            String cur = getText();
            String next = cur.substring(0, start) + content + cur.substring(end);
            int caret = start + content.length();
            setPlainText(next);
            setCaretPosition(Math.min(caret, getText().length()));
            return;
        }
        super.replaceSelection(content);
    }

    /** Chỉ xoá thủ công khi cạnh caret là emoji nhiều char (surrogate / U+FE0F); trả false để Swing xử lý ký tự thường & IME. */
    private boolean deleteEmojiIfAdjacent(boolean forward) {
        if (getSelectionStart() != getSelectionEnd()) return false;
        String text = getText();
        int caret = getCaretPosition();
        int start;
        int end;
        if (forward) {
            if (caret >= text.length()) return false;
            boolean isMulti = Character.isHighSurrogate(text.charAt(caret))
                    || (caret + 1 < text.length() && text.charAt(caret + 1) == '\uFE0F');
            if (!isMulti) return false;
            start = caret;
            end = caret + Character.charCount(text.codePointAt(caret));
            if (end < text.length() && text.charAt(end) == '\uFE0F') end++;
        } else {
            if (caret == 0) return false;
            char prev = text.charAt(caret - 1);
            boolean isMulti = Character.isLowSurrogate(prev) || prev == '\uFE0F';
            if (!isMulti) return false;
            end = caret;
            start = caret - 1;
            if (Character.isLowSurrogate(text.charAt(start))
                    && start > 0 && Character.isHighSurrogate(text.charAt(start - 1))) {
                start--;
            }
            if (text.charAt(start) == '\uFE0F' && start > 0) {
                start--;
                if (Character.isLowSurrogate(text.charAt(start))
                        && start > 0 && Character.isHighSurrogate(text.charAt(start - 1))) {
                    start--;
                }
            }
        }
        try {
            getDocument().remove(start, end - start);
            return true;
        } catch (BadLocationException ignored) {
            return false;
        }
    }

    /** Chèn emoji tại caret dưới dạng icon SVG; document vẫn giữ ký tự Unicode gốc. */
    public void insertEmojiAtCaret(String emoji) {
        if (emoji == null || emoji.isEmpty()) return;
        ImageIcon icon = EmojiAssets.icon(emoji, 20);
        if (icon == null) {
            replaceSelection(emoji);
            return;
        }
        int pos = getCaretPosition();
        SimpleAttributeSet attr = new SimpleAttributeSet();
        StyleConstants.setFontFamily(attr, getFont().getFamily());
        StyleConstants.setFontSize(attr, getFont().getSize());
        StyleConstants.setForeground(attr, Theme.TEXT_DARK);
        StyleConstants.setIcon(attr, icon);
        // Mỗi icon một seq riêng để document không gộp hai emoji giống nhau thành một run.
        attr.addAttribute("emoji-seq", iconSeq++);
        try {
            getStyledDocument().insertString(pos, emoji, attr);
            setCaretPosition(pos + emoji.length());
        } catch (BadLocationException ignored) {
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (placeholder.isEmpty() || !getText().isEmpty()) return;
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setFont(getFont());
        g2.setColor(Theme.TEXT_MUTED);
        Insets m = getMargin();
        FontMetrics fm = g2.getFontMetrics();
        int y = (getHeight() + fm.getAscent() - fm.getDescent()) / 2;
        g2.drawString(placeholder, m.left, y);
        g2.dispose();
    }
}
