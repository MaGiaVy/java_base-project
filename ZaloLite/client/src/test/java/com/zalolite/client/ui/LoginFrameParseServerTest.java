package com.zalolite.client.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Kiểm tra bộ tách "host:port" của màn hình đăng nhập, nguồn gốc lỗi hotspot phổ biến. */
class LoginFrameParseServerTest {

    @Test
    void parsesIpv4WithAndWithoutPort() {
        Object[] a = LoginFrame.parseServer("192.168.137.1:9000");
        assertEquals("192.168.137.1", a[0]);
        assertEquals(9000, a[1]);

        Object[] b = LoginFrame.parseServer(" 192.168.137.1 ");
        assertEquals("192.168.137.1", b[0]);
        assertEquals(9000, b[1]);
    }

    @Test
    void parsesIpv6InBrackets() {
        Object[] v6 = LoginFrame.parseServer("[::1]:9000");
        assertEquals("::1", v6[0]);
        assertEquals(9000, v6[1]);
    }

    @Test
    void rejectsBlankOrMalformedAddress() {
        assertThrows(IllegalArgumentException.class, () -> LoginFrame.parseServer(""));
        assertThrows(IllegalArgumentException.class, () -> LoginFrame.parseServer("host:abc"));
        assertThrows(IllegalArgumentException.class, () -> LoginFrame.parseServer("host:70000"));
        assertThrows(IllegalArgumentException.class, () -> LoginFrame.parseServer("::1:9000"));
    }
}
