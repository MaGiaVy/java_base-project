package com.zalolite.client.ui;

import org.junit.jupiter.api.Test;

import java.awt.Color;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Kiểm tra các token màu chính đạt WCAG AA cho chữ thường (>= 4.5:1) và helper cắt chữ
 * không làm vỡ emoji/surrogate pair.
 */
class ThemeContrastTest {
    private static final double AA_NORMAL = 4.5;

    @Test
    void primaryAndTextColorsMeetWcagAa() {
        assertTrue(Theme.contrastRatio(Color.WHITE, Theme.PRIMARY_RED) >= AA_NORMAL,
                "Chữ trắng trên nút rose phải đạt AA");
        assertTrue(Theme.contrastRatio(Color.WHITE, Theme.PRIMARY_PURPLE) >= AA_NORMAL,
                "Chữ trắng trên tím violet phải đạt AA");
        assertTrue(Theme.contrastRatio(Theme.TEXT_DARK, Theme.SURFACE) >= 7.0,
                "Chữ chính trên nền trắng phải đạt AAA");
        assertTrue(Theme.contrastRatio(Theme.TEXT_MUTED, Theme.SURFACE) >= AA_NORMAL,
                "Chữ phụ trên nền trắng phải đạt AA");
        assertTrue(Theme.contrastRatio(Theme.TEXT_MUTED, Theme.BUBBLE_MINE) >= AA_NORMAL,
                "Chữ phụ trên bong bóng hồng phải đạt AA");
        assertTrue(Theme.contrastRatio(Theme.DANGER_RED, Theme.SURFACE) >= AA_NORMAL,
                "Chữ lỗi trên nền trắng phải đạt AA");
        assertTrue(Theme.contrastRatio(Theme.ONLINE_GREEN, Theme.SURFACE) >= AA_NORMAL,
                "Chữ trạng thái online phải đạt AA");
    }

    @Test
    void truncateKeepsSurrogatePairsIntact() {
        assertEquals("😀…", Theme.truncate("😀😀😀", 2));
        assertEquals("Minh Anh", Theme.truncate("Minh Anh", 20));
        assertEquals("Nguyễn…", Theme.truncate("Nguyễn Văn A", 7));
    }
}
