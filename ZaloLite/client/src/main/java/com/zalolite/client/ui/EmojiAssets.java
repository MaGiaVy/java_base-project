package com.zalolite.client.ui;

import org.apache.batik.transcoder.TranscoderInput;
import org.apache.batik.transcoder.TranscoderOutput;
import org.apache.batik.transcoder.image.ImageTranscoder;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bộ nạp emoji Twemoji offline cho Swing.
 *
 * <p>Ảnh nguồn là SVG (vector) nên được raster hoá một lần ở 96×96 rồi mới vẽ xuống
 * kích thước hiển thị. Cách này tránh lỗi cũ: render 18 px rồi để Windows 125%/150% phóng
 * ảnh bằng nội suy kém, khiến emoji bị răng cưa. PNG 72×72 vẫn được giữ làm phương án dự
 * phòng nếu Batik không đọc được SVG trên một máy lạ.</p>
 */
public final class EmojiAssets {
    private EmojiAssets() {
    }

    public static final String[] PICKER_CATEGORY_NAMES = {
            "Cảm xúc", "Cử chỉ", "Yêu thương", "Đời sống"
    };

    /** Bốn nhóm emoji, mỗi nhóm một lưới 6×6 trong {@link EmojiPicker}. */
    public static final String[][] PICKER_CATEGORIES = {
            {
                    "😀", "😂", "🥰", "😍", "🤩", "😎",
                    "😊", "😉", "😅", "🤣", "😢", "😭",
                    "😮", "😱", "😡", "🤔", "😴", "🥳",
                    "😆", "😋", "😜", "🤪", "😇", "🥺",
                    "😤", "😳", "🤯", "🤗", "🤭", "🫢",
                    "🫣", "😬", "🙄", "🥱", "😵", "😷"
            },
            {
                    "👍", "👎", "👏", "🙌", "🙏", "🤝",
                    "✌️", "🤞", "🤟", "🤘", "🤙", "👋",
                    "💪", "👊", "✊", "🖐️", "👌", "🤌",
                    "🫶", "🫰", "👉", "👈", "👆", "👇",
                    "☝️", "🤛", "🤜", "👐", "🤲", "🫱",
                    "🫲", "🫳", "🦾", "✍️", "💅", "🤳"
            },
            {
                    "❤️", "🩷", "🧡", "💛", "💚", "💙",
                    "💜", "🖤", "🤍", "🤎", "💔", "💕",
                    "💞", "💓", "💗", "💖", "💘", "💝",
                    "❣️", "💋", "🔥", "✨", "⭐", "🌟",
                    "💫", "⚡", "🌈", "☀️", "🌙", "☁️",
                    "🎉", "🎊", "🎈", "🎁", "🎵", "💯"
            },
            {
                    "🍓", "🍇", "🍉", "🍊", "🍋", "🍌",
                    "🍍", "🍎", "🍑", "🍒", "🥝", "🍅",
                    "🥑", "🌽", "🥕", "🍞", "🧀", "🍔",
                    "🍟", "🍕", "🍜", "🍣", "🍩", "🍪",
                    "🎂", "🍰", "🧁", "☕", "🍵", "🧋",
                    "🍺", "🐶", "🐱", "🐼", "🐰", "🦊"
            }
    };

    public static final String[] PICKER_EMOJIS = Arrays.stream(PICKER_CATEGORIES)
            .flatMap(Arrays::stream)
            .toArray(String[]::new);

    public static final String[] REACTION_EMOJIS = {
            "👍", "❤️", "😂", "😮", "😢", "😡"
    };

    /**
     * Ảnh nguồn raster 96×96: đủ nét cho icon logic tới 32 px ở scale 300% (96/32 = 3×),
     * đồng thời chỉ cần raster hoá một lần cho mọi kích thước hiển thị.
     */
    private static final int SOURCE_PX = 96;
    private static final Set<Integer> KNOWN_CODEPOINTS = new HashSet<>();
    private static final Map<String, BufferedImage> RAW_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, ImageIcon> ICON_CACHE = new ConcurrentHashMap<>();
    private static final AtomicBoolean WARMING = new AtomicBoolean(false);
    // shortcut: only highlights single-word @mentions without spaces; upgrade with member-name matching if multi-word mentions need full highlight
    private static final Pattern MENTION_PATTERN = Pattern.compile("@[\\p{L}\\p{N}_]+");

    static {
        registerAll(PICKER_EMOJIS);
        registerAll(REACTION_EMOJIS);
    }

    private static void registerAll(String[] emojis) {
        for (String em : emojis) {
            for (int i = 0; i < em.length(); ) {
                int cp = em.codePointAt(i);
                i += Character.charCount(cp);
                if (cp != 0xFE0F) {
                    KNOWN_CODEPOINTS.add(cp);
                    break;
                }
            }
        }
    }

    public static String toFileKey(String emoji) {
        if (emoji == null || emoji.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < emoji.length(); ) {
            int cp = emoji.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == 0xFE0F) continue;
            if (!sb.isEmpty()) sb.append('-');
            sb.append(Integer.toHexString(cp));
        }
        return sb.toString();
    }

    public static ImageIcon icon(String emoji, int sizePx) {
        if (emoji == null || emoji.isEmpty() || sizePx <= 0) return null;
        String key = toFileKey(emoji);
        if (key.isEmpty()) return null;

        String cacheKey = key + "@" + sizePx;
        ImageIcon cached = ICON_CACHE.get(cacheKey);
        if (cached != null) return cached;

        BufferedImage hiRes = loadSvg(key);
        if (hiRes == null) {
            // Fallback cho máy không có Batik/không parse được SVG: dùng PNG 72×72 sẵn có.
            hiRes = loadPng(key);
        }
        if (hiRes == null) return null;

        ImageIcon icon = new HiDpiEmojiIcon(hiRes, sizePx);
        ICON_CACHE.putIfAbsent(cacheKey, icon);
        return ICON_CACHE.get(cacheKey);
    }

    /**
     * Raster hoá SVG một lần ở {@link #SOURCE_PX} bằng Batik rồi trả {@link BufferedImage}.
     * Dùng {@link BufferedImageTranscoder} thay vì PNGTranscoder để bỏ bước encode/decode PNG
     * (nhanh hơn nhiều và không cần thêm batik-codec).
     */
    private static BufferedImage loadSvg(String key) {
        String cacheKey = key + "@svg";
        BufferedImage cached = RAW_CACHE.get(cacheKey);
        if (cached != null) return cached;

        try (InputStream in = EmojiAssets.class.getResourceAsStream("/emoji/" + key + ".svg")) {
            if (in == null) return null;
            BufferedImageTranscoder transcoder = new BufferedImageTranscoder();
            transcoder.addTranscodingHint(ImageTranscoder.KEY_WIDTH, (float) SOURCE_PX);
            transcoder.addTranscodingHint(ImageTranscoder.KEY_HEIGHT, (float) SOURCE_PX);
            transcoder.transcode(new TranscoderInput(in), (TranscoderOutput) null);
            BufferedImage img = transcoder.image;
            if (img == null) return null;
            RAW_CACHE.putIfAbsent(cacheKey, img);
            return RAW_CACHE.get(cacheKey);
        } catch (Exception e) {
            System.err.println("[WARN] Không raster hoá được SVG " + key + ", dùng PNG dự phòng: " + e.getMessage());
            return null;
        }
    }

    /** Chủ động raster emoji ở nền để lần đầu mở picker không bị khựng vì Batik parse hàng trăm file SVG. */
    public static void warmUpAsync() {
        // Idempotent: ZaloApp gọi trước login, MainFrame gọi lại sau login không tạo thêm thread.
        if (!WARMING.compareAndSet(false, true)) return;
        Thread t = new Thread(() -> {
            try {
                for (String em : PICKER_EMOJIS) {
                    icon(em, 24);
                    icon(em, 18);
                }
                for (String em : REACTION_EMOJIS) {
                    icon(em, 22);
                    icon(em, 14);
                }
            } finally {
                WARMING.set(false);
            }
        }, "emoji-warmup");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    /** Transcoder Batik trả thẳng {@link BufferedImage}, không ghi ra đĩa/PNG. */
    private static final class BufferedImageTranscoder extends ImageTranscoder {
        private BufferedImage image;

        @Override
        public BufferedImage createImage(int width, int height) {
            return new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        }

        @Override
        public void writeImage(BufferedImage img, TranscoderOutput output) {
            this.image = img;
        }
    }

    private static BufferedImage loadPng(String key) {
        String cacheKey = key + "@png72";
        BufferedImage cached = RAW_CACHE.get(cacheKey);
        if (cached != null) return cached;

        try (InputStream in = EmojiAssets.class.getResourceAsStream("/emoji/" + key + ".png")) {
            if (in == null) return null;
            BufferedImage img = ImageIO.read(in);
            if (img == null) return null;
            RAW_CACHE.putIfAbsent(cacheKey, img);
            return RAW_CACHE.get(cacheKey);
        } catch (IOException e) {
            return null;
        }
    }

    public static boolean hasEmoji(String text) {
        if (text == null || text.isEmpty()) return false;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (cp != 0xFE0F && KNOWN_CODEPOINTS.contains(cp)) {
                return true;
            }
        }
        return false;
    }

    public static void insertRichText(JTextPane pane, String text, Color fg, float fontSize) {
        insertRichText(pane, text, fg, fontSize, null);
    }

    public static void insertRichText(JTextPane pane, String text, Color fg, float fontSize, Color mentionColor) {
        StyledDocument doc = pane.getStyledDocument();
        try {
            doc.remove(0, doc.getLength());
            if (text == null || text.isEmpty()) return;

            Font uiFont = Theme.uiFont(fontSize);
            SimpleAttributeSet baseAttr = new SimpleAttributeSet();
            StyleConstants.setFontFamily(baseAttr, uiFont.getFamily());
            StyleConstants.setFontSize(baseAttr, uiFont.getSize());
            if (fg != null) StyleConstants.setForeground(baseAttr, fg);

            SimpleAttributeSet mentionAttr = null;
            if (mentionColor != null) {
                mentionAttr = new SimpleAttributeSet(baseAttr);
                StyleConstants.setBold(mentionAttr, true);
                StyleConstants.setForeground(mentionAttr, mentionColor);
            }

            int iconPx = Math.max(14, Math.round(fontSize * 1.35f));
            Matcher mentionMatcher = mentionAttr != null ? MENTION_PATTERN.matcher(text) : null;
            StringBuilder plain = new StringBuilder();
            int iconSeq = 0;

            for (int i = 0; i < text.length(); ) {
                int cp = text.codePointAt(i);
                int charCount = Character.charCount(cp);

                if (KNOWN_CODEPOINTS.contains(cp)) {
                    String em = new String(Character.toChars(cp));
                    ImageIcon ic = icon(em, iconPx);
                    if (ic != null) {
                        flush(doc, plain, baseAttr);
                        int end = i + charCount;
                        if (end < text.length() && text.charAt(end) == '\uFE0F') end++;
                        // Giữ nguyên chuỗi gốc (kể cả U+FE0F) để copy/nháp/gửi không mất ký tự.
                        String fullEmoji = text.substring(i, end);
                        SimpleAttributeSet iconAttr = new SimpleAttributeSet(baseAttr);
                        StyleConstants.setIcon(iconAttr, ic);
                        iconAttr.addAttribute("emoji-seq", iconSeq++);
                        doc.insertString(doc.getLength(), fullEmoji, iconAttr);
                        i = end;
                        continue;
                    }
                }

                if (mentionMatcher != null && cp == '@' && (i == 0 || !isWordChar(text.codePointBefore(i)))) {
                    mentionMatcher.region(i, text.length());
                    if (mentionMatcher.lookingAt()) {
                        flush(doc, plain, baseAttr);
                        doc.insertString(doc.getLength(), mentionMatcher.group(), mentionAttr);
                        i = mentionMatcher.end();
                        continue;
                    }
                }

                plain.append(text, i, i + charCount);
                i += charCount;
            }
            flush(doc, plain, baseAttr);
        } catch (BadLocationException ignored) {
            // Document offsets are derived directly from doc.getLength().
        }
    }

    private static void flush(StyledDocument doc, StringBuilder plain, SimpleAttributeSet attr) throws BadLocationException {
        if (!plain.isEmpty()) {
            doc.insertString(doc.getLength(), plain.toString(), attr);
            plain.setLength(0);
        }
    }

    private static boolean isWordChar(int cp) {
        return Character.isLetterOrDigit(cp) || cp == '_';
    }

    /**
     * Icon giữ ảnh nguồn 96×96 nhưng báo kích thước logic cho Swing.
     * Khi Swing vẽ ở device scale 125/150/200/300%, Java2D sẽ downsample ảnh nguồn xuống đúng
     * độ phân giải thiết bị, thay vì phóng ảnh 18 px lên.
     */
    private static final class HiDpiEmojiIcon extends ImageIcon {
        private final int logicalSize;

        HiDpiEmojiIcon(Image image, int logicalSize) {
            super(image);
            this.logicalSize = logicalSize;
        }

        @Override
        public int getIconWidth() {
            return logicalSize;
        }

        @Override
        public int getIconHeight() {
            return logicalSize;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.drawImage(getImage(), x, y, logicalSize, logicalSize, null);
            } finally {
                g2.dispose();
            }
        }
    }
}
