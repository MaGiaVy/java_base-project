package com.zalolite.client;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Kiểm tra reply UDP của server, nguồn gốc lỗi "LAN tìm thấy nhưng không kết nối được" trên hotspot. */
class LanDiscoveryTest {

    @Test
    void oldReplyUsesSourceAddress() {
        List<LanDiscovery.DiscoveredServer> list = LanDiscovery.parseReply(
                "192.168.137.1", "ZALOLITE_SERVER:9000:9001");
        assertEquals(1, list.size());
        assertEquals("192.168.137.1", list.get(0).host());
        assertEquals(9000, list.get(0).tcpPort());
        assertEquals(9001, list.get(0).filePort());
    }

    @Test
    void newReplyKeepsSourceAddressAndFiltersInvalidHosts() {
        List<LanDiscovery.DiscoveredServer> list = LanDiscovery.parseReply(
                "192.168.137.1",
                "ZALOLITE_SERVER:9000:9001:192.168.50.114,10.0.0.5,evil.example.com,999.1.1.1");
        assertEquals(3, list.size());
        assertEquals("192.168.137.1", list.get(0).host(), "IP nguồn phải đứng đầu");
        assertTrue(list.stream().anyMatch(s -> s.host().equals("192.168.50.114")));
        assertFalse(list.stream().anyMatch(s -> s.host().contains("evil")));
        assertFalse(list.stream().anyMatch(s -> s.host().startsWith("999.")));
    }

    @Test
    void rejectsMalformedReply() {
        assertTrue(LanDiscovery.parseReply("1.2.3.4", "HELLO").isEmpty());
        assertTrue(LanDiscovery.parseReply("1.2.3.4", "ZALOLITE_SERVER:abc:9001").isEmpty());
        assertTrue(LanDiscovery.parseReply("1.2.3.4", "ZALOLITE_SERVER:0:9001").isEmpty());
        assertTrue(LanDiscovery.parseReply("1.2.3.4", "ZALOLITE_SERVER:9000:70000").isEmpty());
    }

    @Test
    void nonIpv4SourceIsNeverTrusted() {
        assertEquals(1, LanDiscovery.parseReply(
                "evil.example.com", "ZALOLITE_SERVER:9000:9001:10.0.0.5").size());
        assertTrue(LanDiscovery.parseReply(
                "::1", "ZALOLITE_SERVER:9000:9001").isEmpty());
        assertTrue(LanDiscovery.parseReply(
                null, "ZALOLITE_SERVER:9000:9001").isEmpty());
    }

    @Test
    void nonUnicastAddressesAreFiltered() {
        assertTrue(LanDiscovery.parseReply(
                "0.0.0.0", "ZALOLITE_SERVER:9000:9001:0.0.0.0,255.255.255.255,224.1.1.90").isEmpty());
    }

    @Test
    void candidateListIsCappedAgainstAmplification() {
        StringBuilder ips = new StringBuilder();
        for (int i = 1; i <= 500; i++) {
            if (i > 1) ips.append(',');
            ips.append("10.0.").append(i / 250).append('.').append((i % 250) + 1);
        }
        List<LanDiscovery.DiscoveredServer> list = LanDiscovery.parseReply(
                "192.168.137.1", "ZALOLITE_SERVER:9000:9001:" + ips);
        assertTrue(list.size() <= 8, "Không được trả về hàng trăm ứng viên: " + list.size());
        assertEquals("192.168.137.1", list.get(0).host());
    }
}
