package com.zalolite.client.ui;

import com.zalolite.client.Connection;
import com.zalolite.common.Conversation;
import com.zalolite.common.Member;
import com.zalolite.common.Packet;
import com.zalolite.common.PacketType;
import com.zalolite.common.User;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Hộp thoại xem và quản lý thành viên nhóm chat (đổi tên nhóm, thêm/xóa thành viên, rời nhóm).
 * Gửi các gói {@code GROUP_MEMBERS}, {@code GROUP_RENAME}, {@code GROUP_ADD_MEMBER},
 * {@code GROUP_REMOVE_MEMBER} và {@code GROUP_LEAVE} lên server qua kênh TLS (:9000).
 */
public class GroupManageDialog extends JDialog {
    private final Connection conn;
    private final User me;
    private final Conversation conv;
    private final Runnable onLeftGroup;
    private final Consumer<String> onRenamed;

    private final JLabel nameLabel = new JLabel();
    private final JLabel subtitleLabel = new JLabel();
    private final JPanel membersPanel = new JPanel();
    private final JLabel status = new JLabel(" ");
    private final Theme.PillLabel countPill = new Theme.PillLabel("0", Theme.PURPLE_SOFT, Theme.PRIMARY_PURPLE, 10f, false);
    private final Set<Long> memberIds = new HashSet<>();

    public GroupManageDialog(Frame owner, Connection conn, User me, Conversation conv,
                             Consumer<String> onRenamed, Runnable onLeftGroup) {
        super(owner, "Quản lý nhóm - " + conv.name, true);
        this.conn = conn;
        this.me = me;
        this.conv = conv;
        this.onRenamed = onRenamed;
        this.onLeftGroup = onLeftGroup;

        setSize(500, 600);
        setMinimumSize(new Dimension(460, 540));
        setResizable(true);
        setLocationRelativeTo(owner);

        boolean isOwner = me.id == conv.ownerId;

        JPanel root = new JPanel(new BorderLayout(0, 12));
        root.setBackground(Theme.APP_BG);
        root.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));

        // Header card: avatar + tên nhóm + số thành viên + nút đổi tên
        Theme.RoundedPanel header = new Theme.RoundedPanel(
                Theme.RADIUS_LG, Theme.PRIMARY_SOFT, Theme.PURPLE_SOFT, null);
        header.setLayout(new BorderLayout(12, 0));
        header.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        Theme.AvatarBadge avatar = new Theme.AvatarBadge(
                conv.name, 52, Theme.avatarColor(conv.id, true), false, false);
        header.add(avatar, BorderLayout.WEST);

        JPanel headerInfo = new JPanel();
        headerInfo.setOpaque(false);
        headerInfo.setLayout(new BoxLayout(headerInfo, BoxLayout.Y_AXIS));

        nameLabel.setText(Theme.escapeHtml(Theme.truncate(conv.name == null ? "" : conv.name, 34)));
        nameLabel.setToolTipText(conv.name);
        nameLabel.setFont(Theme.uiFont(Font.BOLD, 17f));
        nameLabel.setForeground(Theme.TEXT_DARK);
        nameLabel.setAlignmentX(LEFT_ALIGNMENT);

        subtitleLabel.setFont(Theme.uiFont(12f));
        subtitleLabel.setForeground(Theme.TEXT_MUTED);
        subtitleLabel.setAlignmentX(LEFT_ALIGNMENT);
        updateSubtitle(isOwner);

        headerInfo.add(nameLabel);
        headerInfo.add(Box.createVerticalStrut(3));
        headerInfo.add(subtitleLabel);
        header.add(headerInfo, BorderLayout.CENTER);

        if (isOwner) {
            JButton renameBtn = Theme.softButton("Đổi tên");
            renameBtn.setFont(Theme.uiFont(Font.BOLD, 12f));
            renameBtn.setPreferredSize(new Dimension(78, 34));
            renameBtn.addActionListener(e -> doRename());
            header.add(renameBtn, BorderLayout.EAST);
        }

        // Section title + member list
        JPanel listHeader = new JPanel(new BorderLayout(6, 0));
        listHeader.setOpaque(false);
        JLabel listTitle = new JLabel("Thành viên nhóm");
        listTitle.setFont(Theme.uiFont(Font.BOLD, 13f));
        listTitle.setForeground(Theme.TEXT_DARK);
        countPill.setBorder(BorderFactory.createEmptyBorder(2, 8, 2, 8));
        listHeader.add(listTitle, BorderLayout.CENTER);
        listHeader.add(countPill, BorderLayout.EAST);

        membersPanel.setLayout(new BoxLayout(membersPanel, BoxLayout.Y_AXIS));
        membersPanel.setBackground(Color.WHITE);
        membersPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        JScrollPane scroll = new JScrollPane(membersPanel);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER_PINK));
        scroll.getViewport().setBackground(Color.WHITE);
        scroll.getVerticalScrollBar().setUnitIncrement(16);

        JPanel center = new JPanel(new BorderLayout(0, 8));
        center.setOpaque(false);
        center.add(listHeader, BorderLayout.NORTH);
        center.add(scroll, BorderLayout.CENTER);

        // Footer: trạng thái + hành động
        JPanel bottom = new JPanel(new BorderLayout(0, 8));
        bottom.setOpaque(false);
        status.setFont(Theme.uiFont(12f));
        status.setForeground(Theme.DANGER_RED);
        status.setMinimumSize(new Dimension(0, 20));
        bottom.add(status, BorderLayout.NORTH);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btns.setOpaque(false);
        JButton leaveBtn = Theme.softButton("Rời nhóm");
        leaveBtn.setFont(Theme.uiFont(Font.BOLD, 12f));
        leaveBtn.setForeground(Theme.DANGER_RED);
        leaveBtn.addActionListener(e -> doLeave());
        JButton closeBtn = Theme.softButton("Đóng");
        closeBtn.setFont(Theme.uiFont(Font.BOLD, 12f));
        closeBtn.addActionListener(e -> dispose());
        btns.add(leaveBtn);
        btns.add(closeBtn);
        if (isOwner) {
            JButton addBtn = Theme.primaryButton("+ Thêm thành viên");
            addBtn.setFont(Theme.uiFont(Font.BOLD, 12.5f));
            addBtn.addActionListener(e -> doAddMember());
            btns.add(addBtn);
        }
        bottom.add(btns, BorderLayout.SOUTH);

        root.add(header, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        root.add(bottom, BorderLayout.SOUTH);
        setContentPane(root);

        // Esc đóng hộp thoại, không làm mất thao tác đang chạy.
        getRootPane().registerKeyboardAction(e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);

        loadMembers();
    }

    private void updateSubtitle(boolean isOwner) {
        String role = isOwner ? "Bạn là trưởng nhóm" : "Nhóm chat";
        subtitleLabel.setText(conv.memberCount > 0
                ? conv.memberCount + " thành viên • " + role
                : role);
    }

    /** [UI -> GỬI] Lấy danh sách thành viên hiện tại của nhóm (GROUP_MEMBERS) qua TLS (:9000). */
    private void loadMembers() {
        membersPanel.removeAll();
        JLabel loading = new JLabel("Đang tải thành viên...");
        loading.setFont(Theme.uiFont(12.5f));
        loading.setForeground(Theme.TEXT_MUTED);
        membersPanel.add(loading);
        membersPanel.revalidate();
        membersPanel.repaint();

        Theme.runAsync(
                // [GỬI] Gửi gói GROUP_MEMBERS kèm convId
                () -> conn.request(new Packet(PacketType.GROUP_MEMBERS).put("convId", conv.id)),
                res -> {
                    membersPanel.removeAll();
                    memberIds.clear();
                    if (!res.isOk()) {
                        status.setText(res.str("error"));
                        return;
                    }
                    List<Member> members = res.getList("members", Member.class);
                    countPill.setText(String.valueOf(members.size()));
                    conv.memberCount = members.size();
                    updateSubtitle(me.id == conv.ownerId);
                    boolean isOwner = me.id == conv.ownerId;
                    for (Member m : members) {
                        if (m.user == null) continue;
                        memberIds.add(m.user.id);
                        membersPanel.add(buildMemberRow(m, isOwner));
                        membersPanel.add(Box.createVerticalStrut(6));
                    }
                    membersPanel.revalidate();
                    membersPanel.repaint();
                },
                err -> status.setText(err)
        );
    }

    private JPanel buildMemberRow(Member m, boolean isOwner) {
        Theme.RoundedPanel row = new Theme.RoundedPanel(
                Theme.RADIUS_MD, Theme.SURFACE_ALT, null, Theme.BORDER_PINK);
        row.setLayout(new BorderLayout(10, 0));
        row.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 58));

        Theme.AvatarBadge av = new Theme.AvatarBadge(
                m.user.name, 36, Theme.avatarColor(m.user.id, false), true, m.user.online);
        row.add(av, BorderLayout.WEST);

        JPanel info = new JPanel();
        info.setOpaque(false);
        info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
        String label = m.user.name + (m.user.id == me.id ? " (Bạn)" : "");
        JLabel name = new JLabel(Theme.escapeHtml(Theme.truncate(label, 30)));
        name.setFont(Theme.uiFont(Font.BOLD, 13f));
        name.setForeground(Theme.TEXT_DARK);
        name.setToolTipText(label);
        name.setAlignmentX(LEFT_ALIGNMENT);
        info.add(name);
        if (m.user.phone != null) {
            JLabel phone = new JLabel(Theme.escapeHtml(m.user.phone));
            phone.setFont(Theme.uiFont(11.5f));
            phone.setForeground(Theme.TEXT_MUTED);
            phone.setAlignmentX(LEFT_ALIGNMENT);
            info.add(phone);
        }
        row.add(info, BorderLayout.CENTER);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        right.setOpaque(false);
        if ("OWNER".equalsIgnoreCase(m.role)) {
            Theme.PillLabel ownerPill = new Theme.PillLabel(
                    "Trưởng nhóm", Theme.PURPLE_SOFT, Theme.PRIMARY_PURPLE, 10.5f, false);
            ownerPill.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
            right.add(ownerPill);
        } else if (isOwner && m.user.id != me.id) {
            JButton rm = Theme.softButton("Xoá");
            rm.setFont(Theme.uiFont(Font.BOLD, 11f));
            rm.setForeground(Theme.DANGER_RED);
            rm.setPreferredSize(new Dimension(56, 30));
            rm.addActionListener(e -> doRemoveMember(m.user));
            right.add(rm);
        }
        row.add(right, BorderLayout.EAST);
        return row;
    }

    /** [UI -> GỬI] Trưởng nhóm bấm "Đổi tên": gửi gói GROUP_RENAME qua TLS (:9000). */
    private void doRename() {
        String newName = JOptionPane.showInputDialog(this, "Nhập tên nhóm mới:", conv.name);
        if (newName == null || newName.trim().isEmpty()) return;
        String trimmed = newName.trim();
        Theme.runAsync(
                // [GỬI] Gửi gói GROUP_RENAME kèm convId và tên mới
                () -> conn.request(new Packet(PacketType.GROUP_RENAME)
                        .put("convId", conv.id).put("name", trimmed)),
                res -> {
                    if (!res.isOk()) {
                        status.setText(res.str("error"));
                        return;
                    }
                    conv.name = trimmed;
                    nameLabel.setText(Theme.escapeHtml(Theme.truncate(trimmed, 34)));
                    nameLabel.setToolTipText(trimmed);
                    setTitle("Quản lý nhóm - " + trimmed);
                    if (onRenamed != null) onRenamed.accept(trimmed);
                },
                err -> status.setText(err)
        );
    }

    /** [UI -> GỬI] Trưởng nhóm bấm "+ Thêm thành viên": lấy FRIEND_LIST rồi gửi GROUP_ADD_MEMBER. */
    private void doAddMember() {
        Theme.runAsync(
                // [GỬI] Lấy danh sách bạn bè để lọc ra người chưa ở trong nhóm
                () -> conn.request(new Packet(PacketType.FRIEND_LIST)),
                res -> {
                    if (!res.isOk()) {
                        status.setText(res.str("error"));
                        return;
                    }
                    List<User> candidates = res.getList("friends", User.class).stream()
                            .filter(u -> !memberIds.contains(u.id))
                            .toList();
                    if (candidates.isEmpty()) {
                        JOptionPane.showMessageDialog(this, "Tất cả bạn bè của bạn đều đã ở trong nhóm.");
                        return;
                    }
                    User chosen = (User) JOptionPane.showInputDialog(
                            this, "Chọn bạn để thêm vào nhóm:", "Thêm thành viên",
                            JOptionPane.PLAIN_MESSAGE, null, candidates.toArray(), candidates.get(0));
                    if (chosen == null) return;
                    Theme.runAsync(
                            // [GỬI] Gửi gói GROUP_ADD_MEMBER thêm người được chọn vào nhóm
                            () -> conn.request(new Packet(PacketType.GROUP_ADD_MEMBER)
                                    .put("convId", conv.id).put("userId", chosen.id)),
                            addRes -> {
                                if (!addRes.isOk()) {
                                    status.setText(addRes.str("error"));
                                } else {
                                    status.setText(" ");
                                    loadMembers();
                                }
                            },
                            err -> status.setText(err)
                    );
                },
                err -> status.setText(err)
        );
    }

    /** [UI -> GỬI] Trưởng nhóm bấm "Xoá" thành viên: gửi gói GROUP_REMOVE_MEMBER qua TLS (:9000). */
    private void doRemoveMember(User target) {
        int ok = JOptionPane.showConfirmDialog(this,
                "Xoá " + target.name + " khỏi nhóm?", "Xác nhận", JOptionPane.YES_NO_OPTION);
        if (ok != JOptionPane.YES_OPTION) return;
        Theme.runAsync(
                // [GỬI] Gửi gói GROUP_REMOVE_MEMBER kèm convId và userId cần xóa
                () -> conn.request(new Packet(PacketType.GROUP_REMOVE_MEMBER)
                        .put("convId", conv.id).put("userId", target.id)),
                res -> {
                    if (!res.isOk()) {
                        status.setText(res.str("error"));
                    } else {
                        loadMembers();
                    }
                },
                err -> status.setText(err)
        );
    }

    /** [UI -> GỬI] Bấm "Rời nhóm": gửi gói GROUP_LEAVE qua TLS (:9000) rồi đóng hộp thoại. */
    private void doLeave() {
        int ok = JOptionPane.showConfirmDialog(this,
                "Bạn chắc chắn muốn rời khỏi nhóm \"" + conv.name + "\"?",
                "Rời nhóm", JOptionPane.YES_NO_OPTION);
        if (ok != JOptionPane.YES_OPTION) return;
        Theme.runAsync(
                // [GỬI] Gửi gói GROUP_LEAVE lên server
                () -> conn.request(new Packet(PacketType.GROUP_LEAVE).put("convId", conv.id)),
                res -> {
                    if (!res.isOk()) {
                        status.setText(res.str("error"));
                        return;
                    }
                    if (onLeftGroup != null) onLeftGroup.run();
                    dispose();
                },
                err -> status.setText(err)
        );
    }
}
