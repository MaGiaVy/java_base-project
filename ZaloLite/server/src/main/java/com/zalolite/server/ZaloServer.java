package com.zalolite.server;

import com.zalolite.server.dao.ConversationDao;
import com.zalolite.server.dao.FriendDao;
import com.zalolite.server.dao.MessageDao;
import com.zalolite.server.dao.OtpDao;
import com.zalolite.server.dao.UserDao;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocket;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * [CỔNG/GIAO THỨC] Máy chủ trung tâm ZaloLite (điểm khởi chạy chính của toàn bộ backend).
 * Mở 3 dịch vụ mạng song song:
 * 1. Kênh điều khiển & nhắn tin chính: SSLServerSocket trên TCP cổng 9000 (TLSv1.3 / TLSv1.2), mỗi Client 1 luồng (ClientHandler).
 * 2. Máy chủ truyền tệp nhị phân: FileServer trên TCP cổng 9001.
 * 3. Dịch vụ tự động tìm server trong mạng LAN: DiscoveryResponder trên UDP Multicast/Broadcast cổng 9009.
 */
public class ZaloServer {
    private final int port;
    private final SSLContext ssl;
    /** Bảng quản lý phiên đăng nhập online và điểm cuối P2P của tất cả Client. */
    private final SessionRegistry sessions = new SessionRegistry();
    private final UserDao users;
    private final FriendDao friends;
    private final ConversationDao convs;
    private final MessageDao messages;
    private final OtpDao otps;
    private final MailOtpService mailOtp;
    /** FileServer dùng để xóa tệp đính kèm khi tin nhắn bị thu hồi; null trong unit test. */
    private final FileServer fileServer;
    /** Thread pool tự co giãn để phục vụ đồng thời nhiều kết nối ClientHandler. */
    private final ExecutorService pool = Executors.newCachedThreadPool();
    private volatile SSLServerSocket serverSocket;

    /** Khởi tạo ZaloServer ở chế độ chỉ in OTP ra console (thường dùng cho test). */
    public ZaloServer(int port, SSLContext ssl, Db db) {
        this(port, ssl, db, MailOtpService.consoleOnly(), null);
    }

    /** Khởi tạo ZaloServer cùng toàn bộ tầng DAO truy cập PostgreSQL và dịch vụ gửi mail OTP. */
    public ZaloServer(int port, SSLContext ssl, Db db, MailOtpService mailOtp) {
        this(port, ssl, db, mailOtp, null);
    }

    /** Khởi tạo đầy đủ, kèm FileServer để thu hồi tệp đính kèm khi tin nhắn bị xóa. */
    public ZaloServer(int port, SSLContext ssl, Db db, MailOtpService mailOtp, FileServer fileServer) {
        this.port = port;
        this.ssl = ssl;
        this.users = new UserDao(db);
        this.friends = new FriendDao(db);
        this.convs = new ConversationDao(db);
        this.messages = new MessageDao(db);
        this.otps = new OtpDao(db);
        this.mailOtp = mailOtp != null ? mailOtp : MailOtpService.consoleOnly();
        this.fileServer = fileServer;
    }

    /**
     * [CỔNG/GIAO THỨC] [XỬ LÝ] Nạp chứng chỉ số PKCS12 (.p12) và khởi tạo SSLContext cho kênh TLS phía Server.
     * @param keystorePath đường dẫn file keystore (VD: server/certs/server.p12)
     * @param password mật khẩu mở khóa keystore và private key
     */
    public static SSLContext loadSsl(String keystorePath, String password) throws Exception {
        // [XỬ LÝ] Đọc chứng chỉ và khóa bí mật từ file PKCS12
        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (InputStream in = new FileInputStream(keystorePath)) {
            ks.load(in, password.toCharArray());
        }
        // [XỬ LÝ] Tạo KeyManagerFactory để SSLServerSocket sử dụng khi bắt tay TLS (TLS handshake)
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(ks, password.toCharArray());
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(kmf.getKeyManagers(), null, null);
        return ctx;
    }

    /**
     * [CỔNG/GIAO THỨC] Mở SSLServerSocket lắng nghe kết nối TCP/TLS trên cổng cấu hình (mặc định 9000)
     * và vòng lặp chấp nhận kết nối mới, giao mỗi socket cho một luồng ClientHandler xử lý độc lập.
     */
    public void start() throws Exception {
        // [CỔNG/GIAO THỨC] Bind SSLServerSocket trên cổng TCP (mặc định 9000), chỉ bật TLSv1.3 và TLSv1.2
        serverSocket = (SSLServerSocket) ssl.getServerSocketFactory().createServerSocket(port);
        serverSocket.setEnabledProtocols(new String[]{"TLSv1.3", "TLSv1.2"});
        System.out.println("[INFO] ZaloLite server đang chạy ở cổng " + serverSocket.getLocalPort() + " (TLS)");
        while (!serverSocket.isClosed()) {
            Socket s;
            try {
                // [NHẬN] Chặn chờ kết nối TCP/TLS mới từ Client (3-way TCP handshake + TLS handshake khi đọc/ghi)
                s = serverSocket.accept();
            } catch (Exception e) {
                if (serverSocket.isClosed()) break;
                continue;
            }
            // [XỬ LÝ] Đẩy socket vừa kết nối vào ThreadPool để ClientHandler phục vụ song song
            pool.submit(new ClientHandler(s, sessions, users, friends, convs, messages, otps, mailOtp, fileServer));
        }
    }

    /** Trả về cổng TCP thực tế mà SSLServerSocket đang lắng nghe (-1 nếu chưa mở). */
    public int getLocalPort() {
        return serverSocket == null ? -1 : serverSocket.getLocalPort();
    }

    /** Dừng máy chủ: đóng SSLServerSocket và ngắt các luồng xử lý Client trong thread pool. */
    public void stop() throws Exception {
        if (serverSocket != null) serverSocket.close();
        pool.shutdownNow();
    }

    /**
     * Điểm vào chương trình Server: đọc cấu hình, khởi tạo PostgreSQL, nạp TLS keystore,
     * khởi động FileServer (TCP 9001), DiscoveryResponder (UDP 9009) và ZaloServer (TLS 9000).
     */
    public static void main(String[] args) throws Exception {
        ServerConfig cfg = ServerConfig.load();
        // [CSDL] Khởi tạo kết nối PostgreSQL và tự tạo database/bảng theo schema.sql nếu chưa có
        Db db = Db.fromConfig(cfg);
        db.init();
        // [CỔNG/GIAO THỨC] Nạp chứng chỉ TLS và đọc các cổng mạng từ server.properties
        String keystorePath = cfg.get("keystore.path", "server/certs/server.p12");
        String keystorePass = cfg.get("keystore.password", "zalolite-lab");
        SSLContext ssl = loadSsl(keystorePath, keystorePass);
        int tcpPort = cfg.getInt("port", 9000);
        int filePort = cfg.getInt("file.port", 9001);
        int discoveryPort = cfg.getInt("discovery.port", DiscoveryResponder.DEFAULT_DISCOVERY_PORT);

        // In rõ IP/cổng để người demo biết đưa bạn bè địa chỉ nào (Wi-Fi, hotspot 192.168.137.1, VPN...).
        System.out.println("[INFO] Cấu hình: TCP/TLS " + tcpPort + " | File TCP " + filePort + " | Discovery UDP " + discoveryPort);
        List<String> lanIps = localIPv4Addresses();
        for (String ip : lanIps) {
            System.out.println("[INFO] LAN có thể dùng: " + ip + ":" + tcpPort + " (file " + ip + ":" + filePort + ")");
        }
        if (lanIps.isEmpty()) {
            System.out.println("[WARN] Không thấy IPv4 LAN nào đang bật. Bật Wi-Fi/hotspot rồi chạy lại server.");
        } else {
            if (lanIps.stream().anyMatch(ip -> ip.startsWith("192.168.137."))) {
                System.out.println("[INFO] Windows Hotspot: bạn bè nhập 192.168.137.1:" + tcpPort + " hoặc bấm LAN để tự dò.");
            }
            System.out.println("[INFO] Nếu máy khác không vào được: chạy MO_FIREWALL_ZALOLITE.bat bằng quyền Administrator (mở inbound TCP "
                    + tcpPort + "/" + filePort + ", UDP " + discoveryPort + " cho cả Private và Public — hotspot Windows thường là Public).");
        }
        printCertificateInfo(keystorePath, keystorePass);

        // [CỔNG/GIAO THỨC] Khởi chạy máy chủ truyền tệp nhị phân TCP (mặc định 9001) ở luồng nền
        FileServer fileServer = new FileServer(filePort);
        fileServer.startAsync();
        // [CỔNG/GIAO THỨC] Khởi chạy bộ phản hồi tìm kiếm LAN qua UDP Multicast/Broadcast (mặc định 9009)
        DiscoveryResponder discovery = new DiscoveryResponder(discoveryPort, tcpPort, filePort);
        discovery.startAsync();
        // [CỔNG/GIAO THỨC] Khởi tạo máy chủ chat chính TCP/TLS (mặc định 9000) và đăng ký ShutdownHook dọn tài nguyên
        ZaloServer server = new ZaloServer(tcpPort, ssl, db, new MailOtpService(cfg), fileServer);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try { server.stop(); } catch (Exception ignored) {}
            fileServer.stop();
            discovery.stop();
        }));
        server.start();
    }

    /** Liệt kê IPv4 của máy để log ra màn hình server. */
    private static List<String> localIPv4Addresses() {
        List<String> ips = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface nif = ifaces.nextElement();
                if (!nif.isUp() || nif.isLoopback()) continue;
                Enumeration<InetAddress> addresses = nif.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress a = addresses.nextElement();
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) {
                        ips.add(a.getHostAddress());
                    }
                }
            }
        } catch (Exception ignored) {
            // Không chặn server khởi động nếu không liệt kê được interface.
        }
        return ips;
    }

    /** In subject/validity/SAN của cert để chẩn đoán lỗi TLS do lệch giờ hoặc sai truststore. */
    private static void printCertificateInfo(String keystorePath, String password) {
        try {
            KeyStore ks = KeyStore.getInstance("PKCS12");
            try (InputStream in = new FileInputStream(keystorePath)) {
                ks.load(in, password.toCharArray());
            }
            Enumeration<String> aliases = ks.aliases();
            while (aliases.hasMoreElements()) {
                String alias = aliases.nextElement();
                if (!(ks.getCertificate(alias) instanceof X509Certificate cert)) continue;
                System.out.println("[INFO] TLS cert: " + cert.getSubjectX500Principal());
                System.out.println("[INFO] Hiệu lực: " + cert.getNotBefore() + " → " + cert.getNotAfter());
                System.out.println("[INFO] SAN: " + cert.getSubjectAlternativeNames());
            }
        } catch (Exception e) {
            System.out.println("[WARN] Không đọc được thông tin cert: " + e.getMessage());
        }
    }
}
