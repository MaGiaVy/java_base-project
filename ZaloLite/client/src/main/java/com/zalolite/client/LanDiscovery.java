package com.zalolite.client;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * [CỔNG/GIAO THỨC] Tự động dò tìm ZaloLite Server trong mạng LAN (và localhost) bằng UDP.
 * Gửi gói tin thăm dò ("ZALOLITE_DISCOVER") tới cổng UDP 9009 qua:
 *  - Multicast group 239.1.1.90
 *  - Broadcast toàn cục 255.255.255.255
 *  - Broadcast của từng interface IPv4 (ví dụ 192.168.137.255 của hotspot)
 *  - Localhost 127.0.0.1
 * Server trả lời "ZALOLITE_SERVER:<tcpPort>:<filePort>[:ip1,ip2]".
 *
 * <p>Sau khi nhận reply, client TCP-probe từng IP:cổng để loại bỏ địa chỉ không tới được
 * (VPN, VirtualBox, interface ảo) trước khi điền vào ô đăng nhập.</p>
 */
public final class LanDiscovery {

    /** Nhóm UDP Multicast dùng để quảng bá tìm server trong LAN. */
    public static final String MULTICAST_GROUP = "239.1.1.90";
    /** Cổng UDP mặc định của dịch vụ LAN Discovery trên server. */
    public static final int DEFAULT_DISCOVERY_PORT = 9009;
    /** Chuỗi gói tin thăm dò (probe) client phát đi. */
    public static final String PROBE = "ZALOLITE_DISCOVER";
    /** Tiền tố chuỗi phản hồi hợp lệ từ server. */
    public static final String REPLY_PREFIX = "ZALOLITE_SERVER:";
    private static final int PROBE_ROUNDS = 3;
    private static final int PROBE_INTERVAL_MS = 220;
    private static final int TCP_PROBE_TIMEOUT_MS = 700;
    /** Giới hạn số ứng viên mỗi reply để UDP giả mạo không bắt client TCP-probe hàng trăm địa chỉ. */
    private static final int MAX_DISCOVERY_CANDIDATES = 8;

    public record DiscoveredServer(String host, int tcpPort, int filePort) {
        @Override
        public String toString() {
            return host + ":" + tcpPort;
        }
    }

    private LanDiscovery() {}

    /** Dò tìm server trên cổng UDP mặc định 9009 trong khoảng {@code timeoutMs}. */
    public static List<DiscoveredServer> discover(int timeoutMs) {
        return discover(DEFAULT_DISCOVERY_PORT, timeoutMs);
    }

    /**
     * [CỔNG/GIAO THỨC] Phát probe tới multicast/broadcast của mọi interface rồi thu thập phản hồi.
     * Chỉ trả về server TCP thực sự kết nối được, tránh trường hợp discovery trả IP VPN/VMware.
     */
    public static List<DiscoveredServer> discover(int discoveryPort, int timeoutMs) {
        Map<String, DiscoveredServer> found = new LinkedHashMap<>();
        Set<String> targets = probeTargets();
        byte[] probe = PROBE.getBytes(StandardCharsets.UTF_8);
        long deadline = System.currentTimeMillis() + Math.max(300, timeoutMs);

        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setBroadcast(true);
            // Gửi lặp vài vòng vì gói UDP đầu tiên có thể bị mất khi interface mới bật.
            for (int round = 0; round < PROBE_ROUNDS && System.currentTimeMillis() < deadline; round++) {
                for (String target : targets) {
                    sendProbe(socket, probe, target, discoveryPort);
                }
                if (round + 1 < PROBE_ROUNDS) {
                    try {
                        Thread.sleep(PROBE_INTERVAL_MS);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }

            byte[] buf = new byte[512];
            while (System.currentTimeMillis() < deadline) {
                long remaining = deadline - System.currentTimeMillis();
                if (remaining <= 0) break;
                socket.setSoTimeout((int) remaining);
                DatagramPacket packet = new DatagramPacket(buf, buf.length);
                try {
                    socket.receive(packet);
                } catch (SocketTimeoutException e) {
                    break;
                }
                String reply = new String(packet.getData(), packet.getOffset(), packet.getLength(), StandardCharsets.UTF_8).trim();
                for (DiscoveredServer server : parseReply(packet.getAddress().getHostAddress(), reply)) {
                    found.putIfAbsent(server.host() + ":" + server.tcpPort(), server);
                }
                // Reply giả có thể liệt kê rất nhiều IP; dừng sớm để không biến discovery thành TCP flood.
                if (found.size() >= MAX_DISCOVERY_CANDIDATES) {
                    break;
                }
            }
        } catch (IOException ignored) {
            // Trả về danh sách đã tìm được trước khi socket lỗi.
        }

        // Lọc bằng TCP connect thật: UDP reply có thể đến từ IP không reachable.
        List<DiscoveredServer> reachable = new ArrayList<>();
        for (DiscoveredServer server : found.values()) {
            if (tcpReachable(server.host(), server.tcpPort())) {
                reachable.add(server);
            }
        }
        return reachable.isEmpty() ? new ArrayList<>(found.values()) : reachable;
    }

    /** Tập đích probe: multicast, broadcast toàn cục, broadcast từng interface và loopback. */
    private static Set<String> probeTargets() {
        Set<String> targets = new LinkedHashSet<>();
        targets.add(MULTICAST_GROUP);
        targets.add("255.255.255.255");
        targets.add("127.0.0.1");
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface nif = ifaces.nextElement();
                if (!nif.isUp() || nif.isLoopback()) continue;
                for (InterfaceAddress ia : nif.getInterfaceAddresses()) {
                    InetAddress broadcast = ia.getBroadcast();
                    if (broadcast != null) {
                        targets.add(broadcast.getHostAddress());
                    }
                }
            }
        } catch (IOException ignored) {
            // Vẫn còn multicast/global broadcast/loopback.
        }
        return targets;
    }

    /** [GỬI] Gửi một DatagramPacket UDP chứa chuỗi probe tới địa chỉ host:port. */
    private static void sendProbe(DatagramSocket socket, byte[] probe, String host, int port) {
        try {
            socket.send(new DatagramPacket(probe, probe.length, InetAddress.getByName(host), port));
        } catch (IOException ignored) {
            // Một số card mạng không hỗ trợ broadcast/multicast, bỏ qua đích đó.
        }
    }

    /** Kiểm tra nhanh cổng TCP có mở không (chỉ TCP connect, không gửi dữ liệu TLS). */
    private static boolean tcpReachable(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), TCP_PROBE_TIMEOUT_MS);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Phân tích reply "ZALOLITE_SERVER:<tcpPort>:<filePort>[:ip1,ip2]".
     * Hỗ trợ cả reply cũ chỉ có 2 cổng (dùng IP nguồn của gói UDP).
     */
    static List<DiscoveredServer> parseReply(String sourceHost, String reply) {
        List<DiscoveredServer> out = new ArrayList<>();
        if (reply == null || !reply.startsWith(REPLY_PREFIX)) {
            return out;
        }
        String rest = reply.substring(REPLY_PREFIX.length()).trim();
        String[] parts = rest.split(":", 3);
        if (parts.length < 2) return out;
        try {
            int tcpPort = Integer.parseInt(parts[0].trim());
            int filePort = Integer.parseInt(parts[1].trim());
            if (tcpPort <= 0 || tcpPort > 65535 || filePort <= 0 || filePort > 65535) {
                return out;
            }
            // IP nguồn của gói reply luôn là địa chỉ thực sự định tuyến được tới server.
            // Chỉ nhận IPv4 literal: sourceHost do DatagramPacket cung cấp luôn là IP, còn chuỗi lạ
            // (DNS, IPv6) chỉ xuất hiện khi bị gọi trực tiếp hoặc reply bị giả mạo.
            addCandidate(out, sourceHost, tcpPort, filePort, true);
            if (parts.length == 3 && !parts[2].isBlank()) {
                for (String ip : parts[2].split(",")) {
                    if (out.size() >= MAX_DISCOVERY_CANDIDATES) break;
                    addCandidate(out, ip.trim(), tcpPort, filePort, false);
                }
            }
        } catch (NumberFormatException ignored) {
            // Reply không đúng định dạng.
        }
        return out;
    }

    /** Thêm ứng viên nếu là IPv4 unicast hợp lệ, chưa trùng và danh sách chưa đầy. */
    private static void addCandidate(List<DiscoveredServer> out, String host, int tcpPort,
                                     int filePort, boolean first) {
        if (host == null || !isIpv4(host)) return;
        if (out.size() >= MAX_DISCOVERY_CANDIDATES) return;
        if (out.stream().anyMatch(s -> s.host().equals(host))) return;
        DiscoveredServer server = new DiscoveredServer(host, tcpPort, filePort);
        if (first) out.add(0, server);
        else out.add(server);
    }

    /** Chỉ nhận IPv4 literal, tránh DNS lookup/SSRF từ reply UDP không tin cậy. */
    private static boolean isIpv4(String value) {
        if (value == null) return false;
        String[] parts = value.split("\\.", -1);
        if (parts.length != 4) return false;
        for (String part : parts) {
            if (part.isEmpty() || part.length() > 3) return false;
            for (int i = 0; i < part.length(); i++) {
                if (!Character.isDigit(part.charAt(i))) return false;
            }
            if (Integer.parseInt(part) > 255) return false;
        }
        // Loại 0.0.0.0, multicast (224-239) và 240+ (gồm broadcast 255.255.255.255):
        // đây không phải địa chỉ unicast của một máy chủ mà client có thể TCP-connect tới.
        int first = Integer.parseInt(parts[0]);
        return first != 0 && first < 224;
    }
}
