package com.zalolite.client.ui;

import com.zalolite.client.Connection;
import com.zalolite.client.LanDiscovery;
import com.zalolite.common.Packet;
import com.zalolite.common.PacketType;
import com.zalolite.common.User;

import javax.net.ssl.SSLHandshakeException;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.prefs.Preferences;

/**
 * Màn hình đăng nhập chính của ZaloLite Client.
 * Hỗ trợ:
 *  - Nhập địa chỉ server (ưu tiên server đã lưu, lần đầu tự dò LAN) hoặc bấm nút "LAN" để dò lại qua UDP ({@link LanDiscovery}).
 *  - Đăng nhập qua TLS ({@code LOGIN}), mở {@link MainFrame} khi thành công.
 *  - Mở hộp thoại đăng ký ({@link RegisterDialog}) và quên mật khẩu OTP ({@link ForgotPasswordDialog}).
 */
public class LoginFrame extends JFrame {
    private static final String PREF_SERVER = "server";
    private static final String PREF_FILE_PORT = "filePort";
    private static final Preferences PREFS = Preferences.userNodeForPackage(LoginFrame.class);

    /**
     * Không hard-code localhost: máy bạn bè phải trỏ tới IP laptop chạy server.
     * Ưu tiên server đã đăng nhập thành công lần trước, nếu chưa có thì để trống và tự dò LAN.
     */
    private final JTextField serverField = new JTextField(loadSavedServer());
    private final JTextField phoneField = new JTextField();
    private final JPasswordField passField = new JPasswordField();
    private final JButton loginBtn = Theme.primaryButton("Đăng nhập");
    private final JButton lanBtn = Theme.softButton("🔍 LAN");
    private final JLabel status = new JLabel(" ");
    private int discoveredFilePort = loadSavedServer().isBlank() ? -1 : loadSavedFilePort();

    public LoginFrame() {
        super("ZaloLite - Đăng nhập");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(420, 570);
        setLocationRelativeTo(null);
        setResizable(false);

        JPanel root = new JPanel(new GridBagLayout());
        root.setBackground(new Color(0xEBF3FF));

        Theme.RoundedPanel card = new Theme.RoundedPanel(18, Color.WHITE, null, new Color(0xD6E4FF));
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createEmptyBorder(28, 30, 26, 30));

        Theme.RoundedPanel badge = new Theme.RoundedPanel(16, Theme.PRIMARY_RED);
        badge.setLayout(new GridBagLayout());
        badge.setPreferredSize(new Dimension(54, 54));
        badge.setMaximumSize(new Dimension(54, 54));
        badge.setAlignmentX(CENTER_ALIGNMENT);
        JLabel badgeLetter = new JLabel("Z", SwingConstants.CENTER);
        badgeLetter.setFont(Theme.uiFont(Font.BOLD, 30f));
        badgeLetter.setForeground(Color.WHITE);
        badge.add(badgeLetter);

        JLabel logo = new JLabel("ZaloLite");
        logo.setFont(Theme.uiFont(Font.BOLD, 28f));
        logo.setForeground(Theme.PRIMARY_RED);
        logo.setAlignmentX(CENTER_ALIGNMENT);

        JLabel sub = new JLabel("Đăng nhập tài khoản để kết nối");
        sub.setFont(Theme.uiFont(13f));
        sub.setForeground(Theme.TEXT_MUTED);
        sub.setAlignmentX(CENTER_ALIGNMENT);

        phoneField.putClientProperty("JTextField.placeholderText", "Số điện thoại");
        passField.putClientProperty("JTextField.placeholderText", "Mật khẩu");
        serverField.putClientProperty("JTextField.placeholderText", "IP:port (vd 192.168.137.1:9000)");
        serverField.setToolTipText("Địa chỉ máy chủ, ví dụ 192.168.137.1:9000 hoặc [::1]:9000");

        JButton registerBtn = new JButton("Tạo tài khoản mới");
        registerBtn.setFont(Theme.uiFont(Font.BOLD, 13f));
        registerBtn.setBorderPainted(false);
        registerBtn.setContentAreaFilled(false);
        registerBtn.setForeground(Theme.PRIMARY_RED);
        registerBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        status.setFont(Theme.uiFont(12f));
        status.setForeground(Theme.DANGER_RED);

        card.add(badge);
        card.add(Box.createVerticalStrut(4));
        card.add(logo);
        card.add(Box.createVerticalStrut(4));
        card.add(sub);
        card.add(Box.createVerticalStrut(22));
        JPanel serverRow = new JPanel(new BorderLayout(6, 0));
        serverRow.setOpaque(false);
        serverRow.add(serverField, BorderLayout.CENTER);
        lanBtn.setToolTipText("Tự động tìm máy chủ ZaloLite trong mạng LAN (UDP Multicast)");
        lanBtn.setPreferredSize(new Dimension(78, 40));
        serverRow.add(lanBtn, BorderLayout.EAST);

        for (JComponent c : new JComponent[]{phoneField, passField, serverRow, loginBtn}) {
            c.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
            c.setAlignmentX(CENTER_ALIGNMENT);
            card.add(c);
            card.add(Box.createVerticalStrut(10));
        }
        JButton forgotBtn = new JButton("Quên mật khẩu?");
        forgotBtn.setFont(Theme.uiFont(12.5f));
        forgotBtn.setBorderPainted(false);
        forgotBtn.setContentAreaFilled(false);
        forgotBtn.setForeground(Theme.TEXT_MUTED);
        forgotBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        JPanel linksRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        linksRow.setOpaque(false);
        linksRow.add(registerBtn);
        linksRow.add(forgotBtn);
        linksRow.setAlignmentX(CENTER_ALIGNMENT);

        status.setAlignmentX(CENTER_ALIGNMENT);
        card.add(status);
        card.add(Box.createVerticalStrut(4));
        card.add(linksRow);
        card.setPreferredSize(new Dimension(340, 474));

        root.add(card);
        setContentPane(root);

        // [UI -> GỬI] Gắn sự kiện nút Đăng nhập, phím Enter ở ô mật khẩu, nút dò server LAN và các hộp thoại phụ
        loginBtn.addActionListener(e -> doLogin());
        passField.addActionListener(e -> doLogin());
        lanBtn.addActionListener(e -> discoverLan(true));
        registerBtn.addActionListener(e -> new RegisterDialog(this, serverField.getText()).setVisible(true));
        forgotBtn.addActionListener(e -> new ForgotPasswordDialog(this, serverField.getText()).setVisible(true));

        // Người dùng sửa tay host:port thì không dùng filePort cũ của lần dò trước.
        serverField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { discoveredFilePort = -1; }
            @Override public void removeUpdate(DocumentEvent e) { discoveredFilePort = -1; }
            @Override public void changedUpdate(DocumentEvent e) { discoveredFilePort = -1; }
        });

        // Lần đầu mở app (chưa lưu server): tự dò LAN để không ai phải nhớ IP.
        // Không bật modal chọn server khi tự dò; người dùng bấm nút LAN nếu muốn chọn thủ công.
        if (serverField.getText().isBlank()) {
            SwingUtilities.invokeLater(() -> discoverLan(false));
        }
    }

    private static String loadSavedServer() {
        try {
            return PREFS.get(PREF_SERVER, "");
        } catch (Exception e) {
            return "";
        }
    }

    private static int loadSavedFilePort() {
        try {
            int port = PREFS.getInt(PREF_FILE_PORT, -1);
            return (port > 0 && port <= 65535) ? port : -1;
        } catch (Exception e) {
            return -1;
        }
    }

    private static void saveServer(String value, int filePort) {
        try {
            PREFS.put(PREF_SERVER, value);
            if (filePort > 0 && filePort <= 65535) {
                PREFS.putInt(PREF_FILE_PORT, filePort);
            } else {
                PREFS.remove(PREF_FILE_PORT);
            }
            PREFS.flush();
        } catch (Exception ignored) {
            // Preferences có thể bị chặn trên máy lab; không làm hỏng đăng nhập.
        }
    }

    /** Hiển thị trạng thái nhiều dòng, tự xuống hàng thay vì kéo rộng cửa sổ đăng nhập. */
    private void setStatus(String message, Color color) {
        status.setForeground(color);
        status.setText("<html><div style='width:280px; text-align:center'>"
                + Theme.escapeHtml(message == null ? "" : message) + "</div></html>");
    }

    /**
     * [UI -> GỬI] Phát gói UDP thăm dò cổng 9009 qua {@link LanDiscovery} để tự điền host:port.
     * @param allowPicker true khi người dùng bấm nút LAN (cho chọn nếu có nhiều server);
     *                    false khi tự dò lúc mở app (tránh modal bật bất ngờ).
     */
    private void discoverLan(boolean allowPicker) {
        lanBtn.setEnabled(false);
        setStatus("Đang tìm máy chủ trong LAN...", Theme.TEXT_MUTED);
        Theme.runAsync(
                // [CỔNG/GIAO THỨC] Dò server qua UDP Multicast/Broadcast cổng 9009 trong 1.5 giây
                () -> LanDiscovery.discover(1500),
                found -> {
                    lanBtn.setEnabled(true);
                    if (found.isEmpty()) {
                        setStatus("Không thấy máy chủ nào trong LAN", Theme.PRIMARY_RED_DARK);
                        return;
                    }
                    LanDiscovery.DiscoveredServer chosen = found.get(0);
                    if (allowPicker && found.size() > 1) {
                        JComboBox<LanDiscovery.DiscoveredServer> combo =
                                new JComboBox<>(found.toArray(new LanDiscovery.DiscoveredServer[0]));
                        JPanel pickPanel = new JPanel(new BorderLayout(0, 8));
                        pickPanel.add(new JLabel("Chọn máy chủ tìm thấy:"), BorderLayout.NORTH);
                        pickPanel.add(combo, BorderLayout.CENTER);
                        int pick = JOptionPane.showOptionDialog(this, pickPanel, "Tìm máy chủ LAN",
                                JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null,
                                new Object[]{"Chọn", "Hủy"}, "Chọn");
                        if (pick != 0 || !(combo.getSelectedItem() instanceof LanDiscovery.DiscoveredServer ds)) {
                            setStatus("Đã hủy chọn máy chủ", Theme.TEXT_MUTED);
                            return;
                        }
                        chosen = ds;
                    }
                    serverField.setText(chosen.host() + ":" + chosen.tcpPort());
                    discoveredFilePort = chosen.filePort();
                    setStatus(found.size() > 1 && !allowPicker
                            ? "Tìm thấy " + found.size() + " máy chủ; bấm LAN để chọn"
                            : "Đã tìm thấy: " + chosen.host() + ":" + chosen.tcpPort(),
                            Theme.ONLINE_GREEN);
                },
                err -> {
                    lanBtn.setEnabled(true);
                    setStatus(err, Theme.PRIMARY_RED_DARK);
                }
        );
    }

    /** Tách "host:port"; mặc định cổng 9000; báo lỗi tiếng Việt nếu chuỗi không hợp lệ. */
    static Object[] parseServer(String s) {
        String value = s == null ? "" : s.trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("Nhập IP máy chủ, ví dụ 192.168.137.1:9000");
        }
        String host;
        int port = 9000;
        if (value.startsWith("[")) {
            int end = value.indexOf(']');
            if (end < 0) throw new IllegalArgumentException("Địa chỉ IPv6 không hợp lệ");
            host = value.substring(1, end);
            String rest = value.substring(end + 1).trim();
            if (rest.startsWith(":")) port = parsePort(rest.substring(1));
            else if (!rest.isEmpty()) throw new IllegalArgumentException("Địa chỉ máy chủ không hợp lệ");
        } else {
            int colon = value.lastIndexOf(':');
            if (colon < 0) {
                host = value;
            } else if (value.indexOf(':') != colon) {
                throw new IllegalArgumentException("Địa chỉ IPv6 cần đặt trong dấu [], ví dụ [::1]:9000");
            } else {
                host = value.substring(0, colon).trim();
                port = parsePort(value.substring(colon + 1));
            }
        }
        if (host.isBlank()) throw new IllegalArgumentException("Chưa nhập IP máy chủ");
        return new Object[]{host, port};
    }

    private static int parsePort(String raw) {
        try {
            int port = Integer.parseInt(raw.trim());
            if (port < 1 || port > 65535) throw new NumberFormatException();
            return port;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Cổng phải là số từ 1 đến 65535");
        }
    }

    /** [UI -> GỬI] Xử lý đăng nhập: mở kết nối TLS (:9000), gửi gói LOGIN và mở {@link MainFrame} khi hợp lệ. */
    private void doLogin() {
        String phone = phoneField.getText().trim();
        String pass = new String(passField.getPassword());
        if (phone.isEmpty() || pass.isEmpty()) {
            setStatus("Nhập số điện thoại và mật khẩu", Theme.DANGER_RED);
            return;
        }
        Object[] hp;
        try {
            hp = parseServer(serverField.getText());
        } catch (IllegalArgumentException ex) {
            setStatus(ex.getMessage(), Theme.DANGER_RED);
            serverField.requestFocusInWindow();
            return;
        }
        String host = (String) hp[0];
        int tcpPort = (int) hp[1];
        int fPort = discoveredFilePort;
        String serverText = host + ":" + tcpPort;
        loginBtn.setEnabled(false);
        setStatus("Đang kết nối " + serverText + "...", Theme.TEXT_MUTED);
        Theme.runAsync(() -> {
            // [CỔNG/GIAO THỨC] Mở SSLSocket tới cổng điều khiển (mặc định :9000) và ghi nhớ cổng FileServer (:9001)
            Connection conn = null;
            try {
                conn = new Connection(host, tcpPort, fPort > 0 ? fPort : tcpPort + 1);
                // [GỬI] Gửi gói LOGIN (phone + password) qua kênh TLS và chờ phản hồi
                Packet res = conn.request(new Packet(PacketType.LOGIN).put("phone", phone).put("password", pass));
                if (!res.isOk()) {
                    conn.close();
                    // Lỗi nghiệp vụ (sai mật khẩu, tài khoản bị khóa...) — không bọc thành lỗi mạng.
                    throw new IllegalArgumentException(res.str("error"));
                }
                return new Object[]{conn, res.get("user", User.class)};
            } catch (IllegalArgumentException ex) {
                throw ex;
            } catch (Exception ex) {
                if (conn != null) conn.close();
                throw new Exception(friendlyNetworkError(ex, host, tcpPort));
            }
        }, r -> {
            loginBtn.setEnabled(true);
            saveServer(serverText, fPort > 0 ? fPort : tcpPort + 1);
            new MainFrame((Connection) r[0], (User) r[1]).setVisible(true);
            dispose();
        }, err -> {
            loginBtn.setEnabled(true);
            setStatus(err, Theme.DANGER_RED);
        });
    }

    /** Biến lỗi mạng/TLS khó hiểu thành hướng dẫn cụ thể cho người dùng. */
    private static String friendlyNetworkError(Throwable error, String host, int port) {
        Throwable t = error;
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        String raw = t.getMessage() == null ? "" : t.getMessage();
        String lower = raw.toLowerCase();
        String where = host + ":" + port;
        if (error instanceof UnknownHostException || t instanceof UnknownHostException) {
            return "Không phân giải được tên máy chủ \"" + host + "\". Hãy nhập IP, ví dụ 192.168.137.1:9000.";
        }
        if (error instanceof ConnectException || t instanceof ConnectException) {
            return "Không kết nối được " + where + " (Connection refused). Kiểm tra server đã chạy, đúng IP hotspot và firewall đã mở cổng " + port + ".";
        }
        if (error instanceof SocketTimeoutException || t instanceof SocketTimeoutException) {
            return "Kết nối tới " + where + " bị timeout. Kiểm tra hai máy cùng Wi-Fi/hotspot, đúng IP và firewall.";
        }
        if (error instanceof SSLHandshakeException || t instanceof SSLHandshakeException
                || lower.contains("pkix") || lower.contains("certificate") || lower.contains("certpath")) {
            if (lower.contains("notyetvalid") || lower.contains("not yet valid") || lower.contains("expired")) {
                return "TLS thất bại: chứng chỉ server chưa hiệu lực hoặc đã hết hạn. Đồng bộ ngày giờ hai máy rồi thử lại.";
            }
            return "TLS thất bại: client và server không cùng chứng chỉ. Hãy dùng đúng bộ jar/truststore của server.";
        }
        return "Không đăng nhập được (" + where + "): " + (raw.isBlank() ? error.getClass().getSimpleName() : raw);
    }
}
