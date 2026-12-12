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
import java.awt.geom.Ellipse2D;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.prefs.Preferences;

/**
 * Màn hình đăng nhập chính của ZaloLite Client.
 *
 * <p>Bố cục 2 cột: hero thương hiệu rose–violet bên trái, form đăng nhập bên phải.
 * Hỗ trợ nhập địa chỉ server, tự dò LAN qua UDP ({@link LanDiscovery}), đăng nhập TLS
 * ({@code LOGIN}), mở {@link MainFrame} khi thành công, và các hộp thoại đăng ký/quên mật khẩu.</p>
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
    private final JButton lanBtn = Theme.softButton("Tìm LAN");
    private final JLabel status = new JLabel(" ");
    private int discoveredFilePort = loadSavedServer().isBlank() ? -1 : loadSavedFilePort();

    public LoginFrame() {
        super("ZaloLite - Đăng nhập");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(900, 620);
        setMinimumSize(new Dimension(860, 600));
        setLocationRelativeTo(null);
        setResizable(false);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.APP_BG);
        root.add(new BrandHero(), BorderLayout.WEST);
        root.add(buildFormPanel(), BorderLayout.CENTER);
        setContentPane(root);
        getRootPane().setDefaultButton(loginBtn);

        // [UI -> GỬI] Gắn sự kiện nút Đăng nhập, nút dò server LAN và các hộp thoại phụ
        loginBtn.addActionListener(e -> doLogin());
        passField.addActionListener(e -> doLogin());
        lanBtn.addActionListener(e -> discoverLan(true));
        setupLinks();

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

    /** Hero thương hiệu: gradient rose → violet, các vòng tròn trang trí và thông điệp ngắn. */
    private static final class BrandHero extends JPanel {
        BrandHero() {
            setOpaque(true);
            setPreferredSize(new Dimension(370, 0));
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(BorderFactory.createEmptyBorder(36, 38, 30, 34));

            JPanel brandRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
            brandRow.setOpaque(false);
            brandRow.setAlignmentX(LEFT_ALIGNMENT);

            Theme.RoundedPanel mark = new Theme.RoundedPanel(13, Color.WHITE);
            mark.setLayout(new GridBagLayout());
            mark.setPreferredSize(new Dimension(42, 42));
            mark.setMaximumSize(new Dimension(42, 42));
            JLabel markLetter = new JLabel("Z", SwingConstants.CENTER);
            markLetter.setFont(Theme.uiFont(Font.BOLD, 23f));
            markLetter.setForeground(Theme.PRIMARY_RED);
            mark.add(markLetter);

            JLabel brandName = new JLabel("ZaloLite");
            brandName.setFont(Theme.uiFont(Font.BOLD, 22f));
            brandName.setForeground(Color.WHITE);
            brandRow.add(mark);
            brandRow.add(brandName);

            JLabel kicker = new JLabel("NHẮN TIN TRONG MẠNG LAN");
            kicker.setFont(Theme.uiFont(Font.BOLD, 10.5f));
            kicker.setForeground(new Color(255, 255, 255, 190));
            kicker.setAlignmentX(LEFT_ALIGNMENT);

            JLabel headline = new JLabel("<html><div style='width:290px'>Kết nối nhanh.<br>Gần gũi hơn.</div></html>");
            headline.setFont(Theme.uiFont(Font.BOLD, 31f));
            headline.setForeground(Color.WHITE);
            headline.setAlignmentX(LEFT_ALIGNMENT);

            JLabel body = new JLabel("<html><div style='width:286px'>Nhắn tin, gọi thoại và chia sẻ ảnh/video"
                    + " với bạn bè — trực tiếp trong LAN, không cần internet.</div></html>");
            body.setFont(Theme.uiFont(13.5f));
            body.setForeground(new Color(255, 255, 255, 215));
            body.setAlignmentX(LEFT_ALIGNMENT);

            JPanel features = new JPanel();
            features.setOpaque(false);
            features.setLayout(new BoxLayout(features, BoxLayout.Y_AXIS));
            features.setAlignmentX(LEFT_ALIGNMENT);
            features.add(featureRow("TLS", "Kết nối được mã hoá"));
            features.add(Box.createVerticalStrut(10));
            features.add(featureRow("P2P", "Chuyển tệp tốc độ cao"));
            features.add(Box.createVerticalStrut(10));
            features.add(featureRow("LAN", "Không phụ thuộc internet"));

            JLabel footer = new JLabel("ZaloLite • Java Swing • TLS 1.3");
            footer.setFont(Theme.uiFont(10.5f));
            footer.setForeground(new Color(255, 255, 255, 155));
            footer.setAlignmentX(LEFT_ALIGNMENT);

            add(brandRow);
            add(Box.createVerticalStrut(64));
            add(kicker);
            add(Box.createVerticalStrut(10));
            add(headline);
            add(Box.createVerticalStrut(12));
            add(body);
            add(Box.createVerticalStrut(26));
            add(features);
            add(Box.createVerticalGlue());
            add(footer);
        }

        private static JPanel featureRow(String tag, String text) {
            JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 9, 0));
            row.setOpaque(false);
            row.setAlignmentX(LEFT_ALIGNMENT);
            Theme.PillLabel pill = new Theme.PillLabel(tag, new Color(255, 255, 255, 38), Color.WHITE, 9.5f, false);
            pill.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
            JLabel label = new JLabel(text);
            label.setFont(Theme.uiFont(12f));
            label.setForeground(new Color(255, 255, 255, 220));
            row.add(pill);
            row.add(label);
            return row;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            g2.setPaint(new GradientPaint(0, 0, Theme.RAIL_TOP, w, h, Theme.RAIL_BOTTOM));
            g2.fillRect(0, 0, w, h);

            // Các vòng tròn trang trí rất nhẹ, không ảnh hưởng nội dung.
            g2.setColor(new Color(255, 255, 255, 20));
            g2.fill(new Ellipse2D.Float(w - 120, -80, 250, 250));
            g2.setColor(new Color(255, 255, 255, 14));
            g2.fill(new Ellipse2D.Float(-90, h - 190, 230, 230));
            g2.setColor(new Color(255, 255, 255, 26));
            g2.fill(new Ellipse2D.Float(w - 70, h - 54, 96, 96));
            g2.dispose();
        }
    }

    private JPanel buildFormPanel() {
        JPanel right = new JPanel(new GridBagLayout());
        right.setBackground(Theme.APP_BG);
        right.setBorder(BorderFactory.createEmptyBorder(24, 28, 24, 44));

        Theme.RoundedPanel card = new Theme.RoundedPanel(Theme.RADIUS_XL, Color.WHITE, null, Theme.BORDER_PINK);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createEmptyBorder(28, 32, 26, 32));
        card.setPreferredSize(new Dimension(370, 520));
        card.setMaximumSize(new Dimension(370, 540));

        JPanel titleRow = new JPanel(new BorderLayout(8, 0));
        titleRow.setOpaque(false);
        titleRow.setAlignmentX(LEFT_ALIGNMENT);
        titleRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        JLabel title = new JLabel("Đăng nhập");
        title.setFont(Theme.uiFont(Font.BOLD, 24f));
        title.setForeground(Theme.TEXT_DARK);
        Theme.PillLabel tlsPill = new Theme.PillLabel("TLS", Theme.SUCCESS_SOFT, Theme.ONLINE_GREEN, 10f, false);
        tlsPill.setToolTipText("Kết nối TLS tới máy chủ ZaloLite");
        titleRow.add(title, BorderLayout.CENTER);
        titleRow.add(tlsPill, BorderLayout.EAST);

        JLabel sub = new JLabel("<html><div style='text-align:left'>Chào mừng trở lại! Đăng nhập để kết nối<br>"
                + "tới máy chủ ZaloLite trong mạng LAN.</div></html>");
        sub.setFont(Theme.uiFont(12.5f));
        sub.setForeground(Theme.TEXT_MUTED);
        sub.setAlignmentX(LEFT_ALIGNMENT);
        sub.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));

        phoneField.putClientProperty("JTextField.placeholderText", "09xx xxx xxx");
        phoneField.setToolTipText("Số điện thoại đã đăng ký");
        Theme.styleInput(phoneField);

        passField.putClientProperty("JTextField.placeholderText", "Mật khẩu");
        passField.setToolTipText("Mật khẩu tài khoản");
        Theme.stylePassword(passField);

        serverField.putClientProperty("JTextField.placeholderText", "192.168.137.1:9000");
        serverField.setToolTipText("Địa chỉ máy chủ, ví dụ 192.168.137.1:9000 hoặc [::1]:9000");
        Theme.styleInput(serverField);

        lanBtn.setToolTipText("Tự động tìm máy chủ ZaloLite trong mạng LAN (UDP Multicast)");
        lanBtn.setPreferredSize(new Dimension(92, Theme.INPUT_HEIGHT));
        lanBtn.setMinimumSize(new Dimension(92, Theme.INPUT_HEIGHT));
        lanBtn.setMaximumSize(new Dimension(92, Theme.INPUT_HEIGHT));

        JPanel serverRow = new JPanel(new BorderLayout(8, 0));
        serverRow.setOpaque(false);
        serverRow.setAlignmentX(LEFT_ALIGNMENT);
        serverRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, Theme.INPUT_HEIGHT));
        serverRow.add(serverField, BorderLayout.CENTER);
        serverRow.add(lanBtn, BorderLayout.EAST);

        status.setFont(Theme.uiFont(12f));
        status.setForeground(Theme.DANGER_RED);
        status.setAlignmentX(LEFT_ALIGNMENT);
        status.setMinimumSize(new Dimension(0, 34));
        status.setPreferredSize(new Dimension(0, 34));
        status.setMaximumSize(new Dimension(Integer.MAX_VALUE, 48));
        status.setVerticalAlignment(SwingConstants.TOP);

        loginBtn.setAlignmentX(LEFT_ALIGNMENT);
        loginBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        loginBtn.setPreferredSize(new Dimension(0, 44));
        loginBtn.setFont(Theme.uiFont(Font.BOLD, 13.5f));
        loginBtn.setToolTipText("Đăng nhập bằng TLS (Enter)");

        JLabel serverLabel = Theme.fieldLabel("Máy chủ");
        serverLabel.setAlignmentX(LEFT_ALIGNMENT);
        JLabel phoneLabel = Theme.fieldLabel("Số điện thoại");
        phoneLabel.setAlignmentX(LEFT_ALIGNMENT);
        JLabel passLabel = Theme.fieldLabel("Mật khẩu");
        passLabel.setAlignmentX(LEFT_ALIGNMENT);

        card.add(titleRow);
        card.add(Box.createVerticalStrut(6));
        card.add(sub);
        card.add(Box.createVerticalStrut(20));

        card.add(phoneLabel);
        card.add(Box.createVerticalStrut(6));
        card.add(phoneField);
        card.add(Box.createVerticalStrut(14));

        card.add(passLabel);
        card.add(Box.createVerticalStrut(6));
        card.add(passField);
        card.add(Box.createVerticalStrut(14));

        card.add(serverLabel);
        card.add(Box.createVerticalStrut(6));
        card.add(serverRow);
        card.add(Box.createVerticalStrut(8));
        card.add(status);
        card.add(Box.createVerticalStrut(4));
        card.add(loginBtn);
        card.add(Box.createVerticalStrut(12));

        JPanel linksRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 0));
        linksRow.setOpaque(false);
        linksRow.setAlignmentX(LEFT_ALIGNMENT);
        linksRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
        JButton registerBtn = Theme.linkButton("Tạo tài khoản mới");
        JButton forgotBtn = new Theme.LinkButton("Quên mật khẩu?");
        ((Theme.LinkButton) forgotBtn).setLinkColors(Theme.TEXT_MUTED, Theme.TEXT_DARK);
        registerBtn.addActionListener(e -> new RegisterDialog(this, serverField.getText()).setVisible(true));
        forgotBtn.addActionListener(e -> new ForgotPasswordDialog(this, serverField.getText()).setVisible(true));
        linksRow.add(registerBtn);
        linksRow.add(forgotBtn);
        card.add(linksRow);

        JLabel privacy = new JLabel("Dữ liệu được mã hoá TLS • Không gửi ra ngoài LAN");
        privacy.setFont(Theme.uiFont(10.5f));
        privacy.setForeground(Theme.TEXT_MUTED);
        privacy.setHorizontalAlignment(SwingConstants.CENTER);
        privacy.setAlignmentX(LEFT_ALIGNMENT);
        privacy.setMaximumSize(new Dimension(Integer.MAX_VALUE, 16));
        card.add(Box.createVerticalStrut(4));
        card.add(privacy);

        right.add(card);
        return right;
    }

    private void setupLinks() {
        // Các link đã được gắn action trong buildFormPanel(); giữ hook này để dễ mở rộng sau này.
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
        status.setText("<html><div style='width:292px; text-align:left'>"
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
                        setStatus("Không thấy máy chủ nào trong LAN. Kiểm tra Wi-Fi/hotspot rồi thử lại.", Theme.PRIMARY_RED_DARK);
                        return;
                    }
                    LanDiscovery.DiscoveredServer chosen = found.get(0);
                    if (allowPicker && found.size() > 1) {
                        JComboBox<LanDiscovery.DiscoveredServer> combo =
                                new JComboBox<>(found.toArray(new LanDiscovery.DiscoveredServer[0]));
                        combo.setFont(Theme.uiFont(12.5f));
                        JPanel pickPanel = new JPanel(new BorderLayout(0, 8));
                        pickPanel.setBackground(Theme.APP_BG);
                        JLabel pickLabel = new JLabel("Chọn máy chủ tìm thấy:");
                        pickLabel.setFont(Theme.uiFont(Font.BOLD, 12.5f));
                        pickLabel.setForeground(Theme.TEXT_DARK);
                        pickPanel.add(pickLabel, BorderLayout.NORTH);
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
                            ? "Tìm thấy " + found.size() + " máy chủ; bấm Tìm LAN để chọn"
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
