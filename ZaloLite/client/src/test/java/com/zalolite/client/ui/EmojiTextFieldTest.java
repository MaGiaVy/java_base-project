package com.zalolite.client.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import javax.swing.*;
import javax.swing.text.Element;
import javax.swing.text.StyleConstants;
import java.awt.*;
import java.awt.event.InputMethodEvent;
import java.awt.font.TextAttribute;
import java.awt.im.InputMethodHighlight;
import java.text.AttributedString;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmojiTextFieldTest {

    @Test
    void keepsUnicodeTextAndRendersEmojiAsIcons() {
        EmojiTextField field = new EmojiTextField();
        field.setPlainText("Chào ❤️");
        assertEquals("Chào ❤️", field.getText());

        field.setCaretPosition(field.getText().length());
        field.insertEmojiAtCaret("😂");
        assertEquals("Chào ❤️😂", field.getText());
        assertEquals(2, countIcons(field.getStyledDocument().getDefaultRootElement()));
    }

    @Test
    void pastedEmojiBecomesIcon() {
        EmojiTextField field = new EmojiTextField();
        field.setPlainText("Ok ");
        field.setCaretPosition(field.getText().length());
        field.replaceSelection("😀");
        assertEquals("Ok 😀", field.getText());
        assertEquals(1, countIcons(field.getStyledDocument().getDefaultRootElement()));
    }

    @Test
    void typedTextUsesUiFont() {
        EmojiTextField field = new EmojiTextField();
        field.replaceSelection("A");
        assertEquals(Theme.uiFont(14f).getFamily(), StyleConstants.getFontFamily(
                field.getStyledDocument().getCharacterElement(0).getAttributes()));
    }

    @Test
    void pastedNewlinesBecomeSpaces() {
        EmojiTextField field = new EmojiTextField();
        field.setPlainText("Ok");
        field.setCaretPosition(field.getText().length());
        field.replaceSelection("\r\nA");
        assertEquals("Ok  A", field.getText());
    }

    @Test
    void backspaceDeletesWholeEmoji() {
        EmojiTextField field = new EmojiTextField();
        field.setPlainText("a❤️😀");
        field.setCaretPosition(field.getText().length());

        field.getActionMap().get("emoji-delete-prev")
                .actionPerformed(new java.awt.event.ActionEvent(field, 0, ""));
        assertEquals("a❤️", field.getText());

        field.getActionMap().get("emoji-delete-prev")
                .actionPerformed(new java.awt.event.ActionEvent(field, 0, ""));
        assertEquals("a", field.getText());
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    void imeVietnameseAndEmojiDoesNotFreezeLayout() throws Exception {
        if (GraphicsEnvironment.isHeadless()) return;
        SwingUtilities.invokeAndWait(() -> {
            JFrame frame = new JFrame();
            try {
                EmojiTextField field = new EmojiTextField();
                JPanel shell = new JPanel(new BorderLayout());
                shell.setPreferredSize(new Dimension(0, 44));
                JScrollPane sp = new JScrollPane(field,
                        JScrollPane.VERTICAL_SCROLLBAR_NEVER, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
                shell.add(sp, BorderLayout.CENTER);
                frame.add(shell, BorderLayout.SOUTH);
                frame.setSize(450, 150);
                frame.setVisible(true);
                frame.validate();

                // Khi rỗng, ô nhập phải phủ trọn viewport để click vào bất kỳ đâu cũng focus và gõ được.
                assertTrue(field.getWidth() >= sp.getViewport().getWidth(),
                        "Empty EmojiTextField width (" + field.getWidth() + ") must fill viewport (" + sp.getViewport().getWidth() + ")");
                assertEquals(field, SwingUtilities.getDeepestComponentAt(sp, sp.getWidth() / 2, sp.getHeight() / 2));

                // Mô phỏng bộ gõ IME tiếng Việt Windows + chèn emoji vượt quá bề rộng ô nhập
                field.dispatchEvent(imeEvent(field, "an", 0));
                field.dispatchEvent(imeEvent(field, "anh ", 4));
                field.insertEmojiAtCaret("😀");
                for (int i = 0; i < 20; i++) {
                    field.dispatchEvent(imeEvent(field, "tiếng", 0));
                    field.dispatchEvent(imeEvent(field, "tiếng ", 6));
                    frame.validate();
                }
                assertTrue(field.getText().contains("😀"));
                assertTrue(field.getText().contains("tiếng"));
            } finally {
                frame.dispose();
            }
        });
    }

    private static InputMethodEvent imeEvent(Component src, String text, int committed) {
        AttributedString as = new AttributedString(text);
        if (committed < text.length()) {
            as.addAttribute(TextAttribute.INPUT_METHOD_HIGHLIGHT,
                    InputMethodHighlight.SELECTED_RAW_TEXT_HIGHLIGHT, committed, text.length());
        }
        return new InputMethodEvent(src, InputMethodEvent.INPUT_METHOD_TEXT_CHANGED,
                as.getIterator(), committed, null, null);
    }

    private static int countIcons(Element el) {
        if (el.isLeaf()) {
            return StyleConstants.getIcon(el.getAttributes()) != null ? 1 : 0;
        }
        int total = 0;
        for (int i = 0; i < el.getElementCount(); i++) {
            total += countIcons(el.getElement(i));
        }
        return total;
    }
}
