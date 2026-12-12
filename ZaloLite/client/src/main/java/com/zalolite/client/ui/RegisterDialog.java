package com.zalolite.client.ui;

import com.zalolite.client.Connection;
import com.zalolite.common.Packet;
import com.zalolite.common.PacketType;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;

/**
 * Hộp thoại đăng ký tài khoản mới.
 * Mở kết nối TLS tạm tới server (:9000), gửi gói {@code REGISTER} và đóng kết nối sau khi nhận phản hồi.
 */
public class RegisterDialog extends JDialog {
    public RegisterDialog(Frame owner, String server) {
        super(owner, "ZaloLite - Tạo tài khoản", true);
        setSize(430, 640);
        setMinimumSize(new Dimension(400, 600));
        setResizable(false);
        setLocationRelativeTo(owner);

        JTextField phone = new JTextField();
        JTextField name = new JTextField();
        JTextField email = new JTextField();
        JPasswordField pass = new JPasswordField();
        JPasswordField pass2 = new JPasswordField();
        JLabel status = new JLabel(" ");
        status.setFont(Theme.uiFont(12f));
        status.setForeground(Theme.DANGER_RED);
        status.setAlignmentX(LEFT_ALIGNMENT);
        JButton ok = Theme.primaryButton("Đăng ký");
        ok.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        ok.setPreferredSize(new Dimension(0, 42));
        ok.setAlignmentX(LEFT_ALIGNMENT);

        Theme.styleInput(phone);
        Theme.styleInput(name);
        Theme.styleInput(email);
        Theme.stylePassword(pass);
        Theme.stylePassword(pass2);
        phone.putClientProperty("JTextField.placeholderText", "09xx xxx xxx");
        name.putClientProperty("JTextField.placeholderText", "Tên hiển thị");
        email.putClientProperty("JTextField.placeholderText", "name@example.com");
        pass.putClientProperty("JTextField.placeholderText", "Ít nhất 6 ký tự");
        pass2.putClientProperty("JTextField.placeholderText", "Nhập lại mật khẩu");

        JPanel form = new JPanel();
        form.setBackground(Theme.APP_BG);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        JLabel title = new JLabel("Tạo tài khoản ZaloLite");
        title.setFont(Theme.uiFont(Font.BOLD, 20f));
        title.setForeground(Theme.TEXT_DARK);
        title.setAlignmentX(LEFT_ALIGNMENT);
        JLabel sub = new JLabel("<html><div style='width:330px'>Chỉ mất một phút để bắt đầu nhắn tin"
                + " cùng bạn bè trong LAN.</div></html>");
        sub.setFont(Theme.uiFont(12f));
        sub.setForeground(Theme.TEXT_MUTED);
        sub.setAlignmentX(LEFT_ALIGNMENT);

        form.add(title);
        form.add(Box.createVerticalStrut(4));
        form.add(sub);
        form.add(Box.createVerticalStrut(16));

        addField(form, "Số điện thoại", phone);
        addField(form, "Tên hiển thị", name);
        addField(form, "Email (để lấy lại mật khẩu)", email);
        addField(form, "Mật khẩu (ít nhất 6 ký tự)", pass);
        addField(form, "Nhập lại mật khẩu", pass2);
        form.add(status);
        form.add(Box.createVerticalStrut(6));
        form.add(ok);

        setContentPane(form);
        getRootPane().setDefaultButton(ok);
        getRootPane().registerKeyboardAction(e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);

        // [UI -> GỬI] Bấm nút "Đăng ký": mở kết nối TLS tạm (:9000) và gửi gói REGISTER chứa SĐT, tên, email, mật khẩu
        ok.addActionListener(e -> {
            String p1 = new String(pass.getPassword());
            if (!p1.equals(new String(pass2.getPassword()))) {
                status.setText("Mật khẩu nhập lại không khớp");
                return;
            }
            ok.setEnabled(false);
            status.setText(" ");
            Theme.runAsync(() -> {
                Object[] hp = LoginFrame.parseServer(server);
                // [CỔNG/GIAO THỨC] Tạo SSLSocket kết nối tạm tới cổng điều khiển server (mặc định :9000)
                Connection conn = new Connection((String) hp[0], (int) hp[1]);
                try {
                    // [GỬI] Gửi yêu cầu REGISTER và chờ server xác nhận
                    return conn.request(new Packet(PacketType.REGISTER)
                            .put("phone", phone.getText().trim())
                            .put("name", name.getText().trim())
                            .put("email", email.getText().trim())
                            .put("password", p1));
                } finally {
                    conn.close();
                }
            }, res -> {
                ok.setEnabled(true);
                if (res.isOk()) {
                    JOptionPane.showMessageDialog(RegisterDialog.this, "Đăng ký thành công, hãy đăng nhập.");
                    dispose();
                } else {
                    status.setText(res.str("error"));
                }
            }, err -> {
                ok.setEnabled(true);
                status.setText(err);
            });
        });
    }

    private static void addField(JPanel form, String label, JTextField field) {
        JLabel l = Theme.fieldLabel(label);
        l.setAlignmentX(LEFT_ALIGNMENT);
        form.add(l);
        form.add(Box.createVerticalStrut(5));
        form.add(field);
        form.add(Box.createVerticalStrut(12));
    }
}
