package com.zalolite.client.ui;

import com.zalolite.client.MediaCache;
import javafx.application.Platform;
import javafx.embed.swing.JFXPanel;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.util.Duration;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Trình phát video MP4 nhúng trực tiếp trong Swing (MessageBubble & hộp thoại phóng to) dùng OpenJFX Media.
 * Khởi tạo lười (lazy): chỉ tạo {@link JFXPanel} và {@link MediaPlayer} khi người dùng bấm phát.
 */
public class VideoPlayerPane extends JPanel {
    private static final Color VIEWPORT_BG = new Color(0x111827);
    private static final Color CONTROL_BG = new Color(0x1F2937);
    private static final Color TEXT_LIGHT = new Color(0xF9FAFB);
    private static final Color TEXT_SUB = new Color(0xD1D5DB);
    private static final int INLINE_WIDTH = 300;
    private static final int INLINE_HEIGHT = 244;
    private static final int INLINE_VIDEO_HEIGHT = 178;
    private static final int SLIDER_MAX = 1000;

    private static final String CARD_PREVIEW = "preview";
    private static final String CARD_VIDEO = "video";
    private static final String CARD_ERROR = "error";

    static {
        // Giữ JavaFX toolkit sống khi đóng hộp thoại video hoặc tháo JFXPanel
        try {
            Platform.setImplicitExit(false);
        } catch (Throwable ignored) {
        }
    }

    private final File videoFile;
    private final String fileName;
    private final Runnable onDownloadClick;
    private final Runnable onOpenExternal;
    private final boolean dialogMode;

    private final CardLayout viewportCards = new CardLayout();
    private final JPanel viewport = new JPanel(viewportCards);
    private final JPanel fxHost = new JPanel(new BorderLayout());
    private final ControlButton playPauseBtn;
    private final JSlider seekSlider;
    private final JLabel timeLabel;
    private final ControlButton muteBtn;
    private final ControlButton fullBtn;

    private final AtomicBoolean disposed = new AtomicBoolean(false);
    private final AtomicBoolean syncingSlider = new AtomicBoolean(false);

    private JFXPanel fxPanel;
    private volatile MediaPlayer mediaPlayer;
    private volatile boolean initialized;
    private volatile boolean playing;
    private volatile boolean atEnd;
    private volatile boolean muted;
    private volatile boolean failed;
    private volatile double totalDurationMs;
    private int playRetries;

    public VideoPlayerPane(File videoFile, String fileName, long fileSize,
                           Runnable onDownloadClick, Runnable onOpenExternal) {
        this(videoFile, fileName, fileSize, onDownloadClick, onOpenExternal, false);
    }

    private VideoPlayerPane(File videoFile, String fileName, long fileSize,
                            Runnable onDownloadClick, Runnable onOpenExternal, boolean dialogMode) {
        this.videoFile = videoFile;
        this.fileName = (fileName != null && !fileName.isBlank())
                ? fileName
                : (videoFile != null ? videoFile.getName() : "Video");
        this.onDownloadClick = onDownloadClick;
        this.onOpenExternal = onOpenExternal;
        this.dialogMode = dialogMode;

        setOpaque(false);
        setLayout(new BorderLayout(0, 0));
        setBorder(BorderFactory.createEmptyBorder(3, 3, 3, 3));
        if (!dialogMode) {
            Dimension pref = new Dimension(INLINE_WIDTH, INLINE_HEIGHT);
            setPreferredSize(pref);
            setMinimumSize(pref);
            setMaximumSize(pref);
        }

        viewport.setOpaque(true);
        viewport.setBackground(VIEWPORT_BG);
        if (!dialogMode) {
            viewport.setPreferredSize(new Dimension(INLINE_WIDTH - 6, INLINE_VIDEO_HEIGHT));
        }

        fxHost.setOpaque(true);
        fxHost.setBackground(VIEWPORT_BG);

        viewport.add(buildPreviewCard(fileSize), CARD_PREVIEW);
        viewport.add(fxHost, CARD_VIDEO);
        viewport.add(buildErrorCard(), CARD_ERROR);
        viewportCards.show(viewport, CARD_PREVIEW);
        add(viewport, BorderLayout.CENTER);

        playPauseBtn = new ControlButton(ControlKind.PLAY, "Phát / Tạm dừng");
        playPauseBtn.addActionListener(e -> togglePlayPause());

        // FlatLaf đọc màu slider từ UIManager; đặt trước khi tạo để thanh tua theo màu thương hiệu.
        UIManager.put("Slider.thumbColor", Theme.PRIMARY_RED);
        UIManager.put("Slider.trackColor", new Color(0x4B5563));
        UIManager.put("Slider.hoverThumbColor", Theme.PRIMARY_RED_DARK);
        seekSlider = new JSlider(0, SLIDER_MAX, 0);
        seekSlider.setOpaque(false);
        seekSlider.setFocusable(false);
        seekSlider.setEnabled(false);
        seekSlider.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        seekSlider.addChangeListener(e -> onSliderChanged());

        timeLabel = new JLabel("00:00 / 00:00");
        timeLabel.setFont(Theme.uiFont(10.5f));
        timeLabel.setForeground(TEXT_SUB);
        timeLabel.setBorder(BorderFactory.createEmptyBorder(0, 3, 0, 3));

        muteBtn = new ControlButton(ControlKind.VOLUME, "Tắt / Bật tiếng");
        muteBtn.addActionListener(e -> toggleMute());

        fullBtn = new ControlButton(ControlKind.FULLSCREEN, "Xem toàn màn hình");
        fullBtn.setVisible(!dialogMode);
        fullBtn.addActionListener(e -> openFullDialog());

        ControlButton downloadBtn = new ControlButton(ControlKind.SAVE, "Tải video về máy");
        downloadBtn.setVisible(onDownloadClick != null);
        downloadBtn.addActionListener(e -> {
            if (this.onDownloadClick != null) this.onDownloadClick.run();
        });

        JPanel leftControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 0));
        leftControls.setOpaque(false);
        leftControls.add(playPauseBtn);
        leftControls.add(timeLabel);

        JPanel rightControls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 1, 0));
        rightControls.setOpaque(false);
        rightControls.add(muteBtn);
        if (!dialogMode) {
            rightControls.add(fullBtn);
        }
        rightControls.add(downloadBtn);

        // Hai hàng: thanh tua chiếm trọn chiều ngang (dễ kéo), hàng dưới là nút điều khiển.
        JPanel buttonsRow = new JPanel(new BorderLayout());
        buttonsRow.setOpaque(false);
        buttonsRow.add(leftControls, BorderLayout.WEST);
        buttonsRow.add(rightControls, BorderLayout.EAST);

        JPanel sliderRow = new JPanel(new BorderLayout());
        sliderRow.setOpaque(false);
        sliderRow.setBorder(BorderFactory.createEmptyBorder(0, 1, 0, 1));
        sliderRow.add(seekSlider, BorderLayout.CENTER);

        JPanel controlBar = new JPanel(new BorderLayout(0, 0));
        controlBar.setOpaque(true);
        controlBar.setBackground(CONTROL_BG);
        controlBar.setBorder(BorderFactory.createEmptyBorder(2, 6, 3, 6));
        controlBar.add(sliderRow, BorderLayout.NORTH);
        controlBar.add(buttonsRow, BorderLayout.CENTER);

        add(controlBar, BorderLayout.SOUTH);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(VIEWPORT_BG);
        g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 14, 14));
        g2.dispose();
        super.paintComponent(g);
    }

    private JPanel buildPreviewCard(long fileSize) {
        JPanel preview = new JPanel(new BorderLayout());
        preview.setBackground(VIEWPORT_BG);
        preview.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        String meta = this.fileName + (fileSize > 0 ? " · " + formatFileSize(fileSize) : "");
        String shown = meta.length() > 38 ? meta.substring(0, 37) + "…" : meta;
        JLabel title = new JLabel("🎬 " + shown);
        title.setFont(Theme.emojiFont(11f));
        title.setForeground(TEXT_SUB);
        title.setToolTipText(meta);
        title.setBorder(BorderFactory.createEmptyBorder(6, 8, 2, 8));
        preview.add(title, BorderLayout.NORTH);

        JButton centerPlay = new JButton("▶ Phát");
        centerPlay.setFont(Theme.emojiFont(Font.BOLD, 13f));
        centerPlay.setBackground(Theme.PRIMARY_RED);
        centerPlay.setForeground(Color.WHITE);
        centerPlay.setFocusPainted(false);
        centerPlay.setBorder(BorderFactory.createEmptyBorder(8, 18, 8, 18));
        centerPlay.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        centerPlay.addActionListener(e -> startPlayback());

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 4));
        actions.setOpaque(false);
        actions.add(centerPlay);
        if (onDownloadClick != null) {
            JButton previewSave = Theme.softButton("💾 Lưu video");
            previewSave.setFont(Theme.emojiFont(Font.BOLD, 12f));
            previewSave.addActionListener(e -> onDownloadClick.run());
            actions.add(previewSave);
        }

        JPanel centerWrap = new JPanel(new GridBagLayout());
        centerWrap.setOpaque(false);
        centerWrap.add(actions);
        preview.add(centerWrap, BorderLayout.CENTER);

        MouseAdapter clickPlay = new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e)) startPlayback();
            }
        };
        preview.addMouseListener(clickPlay);
        centerWrap.addMouseListener(clickPlay);
        return preview;
    }

    private JPanel buildErrorCard() {
        JPanel err = new JPanel();
        err.setBackground(VIEWPORT_BG);
        err.setLayout(new BoxLayout(err, BoxLayout.Y_AXIS));
        err.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        JLabel msg = new JLabel("<html><div style='width:220px; text-align:center'>"
                + "Không xem trực tiếp được video này.<br>Lưu hoặc mở bằng trình phát.</div></html>",
                SwingConstants.CENTER);
        msg.setFont(Theme.uiFont(Font.BOLD, 11.5f));
        msg.setForeground(TEXT_LIGHT);
        msg.setAlignmentX(CENTER_ALIGNMENT);

        JButton openBtn = Theme.primaryButton("Mở bằng trình phát máy");
        openBtn.setFont(Theme.uiFont(Font.BOLD, 11.5f));
        openBtn.setAlignmentX(CENTER_ALIGNMENT);
        openBtn.setVisible(onOpenExternal != null);
        openBtn.addActionListener(e -> {
            if (onOpenExternal != null) onOpenExternal.run();
        });

        JButton saveBtn = Theme.softButton("💾 Lưu video");
        saveBtn.setFont(Theme.emojiFont(Font.BOLD, 11.5f));
        saveBtn.setAlignmentX(CENTER_ALIGNMENT);
        saveBtn.setVisible(onDownloadClick != null);
        saveBtn.addActionListener(e -> {
            if (onDownloadClick != null) onDownloadClick.run();
        });

        err.add(Box.createVerticalGlue());
        err.add(msg);
        err.add(Box.createVerticalStrut(10));
        err.add(openBtn);
        err.add(Box.createVerticalStrut(6));
        err.add(saveBtn);
        err.add(Box.createVerticalGlue());
        return err;
    }

    private enum ControlKind { PLAY, PAUSE, VOLUME, MUTE, FULLSCREEN, SAVE }

    /**
     * Nút điều khiển vẽ icon bằng Java2D thay vì glyph/emoji — tránh ô "..." khi font
     * hệ thống thiếu ký tự ▶/⏸/🔊/⛶, đồng thời giữ kích thước ổn định ở mọi DPI.
     */
    private static final class ControlButton extends JButton {
        private ControlKind kind;

        ControlButton(ControlKind kind, String tooltip) {
            this.kind = kind;
            setToolTipText(tooltip);
            getAccessibleContext().setAccessibleName(tooltip);
            setForeground(TEXT_LIGHT);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            Dimension d = new Dimension(28, 28);
            setPreferredSize(d);
            setMinimumSize(d);
            setMaximumSize(d);
        }

        void setKind(ControlKind kind) {
            this.kind = kind;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            if (isEnabled() && (getModel().isRollover() || getModel().isPressed())) {
                g2.setColor(new Color(255, 255, 255, getModel().isPressed() ? 34 : 20));
                g2.fillRoundRect(0, 0, w, h, 8, 8);
            }
            g2.setColor(isEnabled() ? getForeground() : new Color(0x9CA3AF));
            g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            double cx = w / 2.0;
            double cy = h / 2.0;
            switch (kind) {
                case PLAY -> {
                    Path2D p = new Path2D.Double();
                    p.moveTo(cx - 4.5, cy - 6);
                    p.lineTo(cx + 6, cy);
                    p.lineTo(cx - 4.5, cy + 6);
                    p.closePath();
                    g2.fill(p);
                }
                case PAUSE -> {
                    g2.fillRoundRect((int) cx - 5, (int) cy - 6, 4, 12, 2, 2);
                    g2.fillRoundRect((int) cx + 1, (int) cy - 6, 4, 12, 2, 2);
                }
                case VOLUME, MUTE -> {
                    Path2D speaker = new Path2D.Double();
                    speaker.moveTo(cx - 8, cy - 2.5);
                    speaker.lineTo(cx - 4, cy - 2.5);
                    speaker.lineTo(cx, cy - 7);
                    speaker.lineTo(cx, cy + 7);
                    speaker.lineTo(cx - 4, cy + 2.5);
                    speaker.lineTo(cx - 8, cy + 2.5);
                    speaker.closePath();
                    g2.fill(speaker);
                    if (kind == ControlKind.MUTE) {
                        g2.drawLine((int) cx + 3, (int) cy - 3, (int) cx + 8, (int) cy + 3);
                        g2.drawLine((int) cx + 3, (int) cy + 3, (int) cx + 8, (int) cy - 3);
                    } else {
                        g2.drawArc((int) cx - 1, (int) cy - 4, 8, 8, -50, 100);
                        g2.drawArc((int) cx - 1, (int) cy - 7, 14, 14, -50, 100);
                    }
                }
                case FULLSCREEN -> {
                    int x1 = (int) cx - 7, x2 = (int) cx + 7;
                    int y1 = (int) cy - 7, y2 = (int) cy + 7;
                    g2.drawLine(x1, y1 + 4, x1, y1);
                    g2.drawLine(x1, y1, x1 + 4, y1);
                    g2.drawLine(x2 - 4, y1, x2, y1);
                    g2.drawLine(x2, y1, x2, y1 + 4);
                    g2.drawLine(x1, y2 - 4, x1, y2);
                    g2.drawLine(x1, y2, x1 + 4, y2);
                    g2.drawLine(x2 - 4, y2, x2, y2);
                    g2.drawLine(x2, y2 - 4, x2, y2);
                }
                case SAVE -> {
                    g2.drawLine((int) cx, (int) cy - 7, (int) cx, (int) cy + 3);
                    g2.drawLine((int) cx - 4, (int) cy - 1, (int) cx, (int) cy + 3);
                    g2.drawLine((int) cx + 4, (int) cy - 1, (int) cx, (int) cy + 3);
                    g2.drawLine((int) cx - 7, (int) cy + 7, (int) cx + 7, (int) cy + 7);
                }
            }
            g2.dispose();
        }
    }

    private void startPlayback() {
        if (disposed.get() || failed) return;
        if (videoFile == null || !videoFile.isFile()) {
            showErrorState();
            return;
        }
        if (initialized) {
            resumeOrPause(true);
            return;
        }
        if (fxPanel == null) {
            try {
                // Khởi tạo JFXPanel trên Swing EDT sẽ kích hoạt JavaFX toolkit an toàn
                fxPanel = new JFXPanel();
            } catch (Throwable ex) {
                // Linux thiếu native JavaFX (trước đây pom chỉ có classifier win):
                // hiển thị card lỗi có nút Lưu video thay vì để initialized=true rồi treo im lặng.
                System.err.println("[WARN] Không khởi tạo được JavaFX: " + ex);
                initialized = false;
                showErrorState();
                return;
            }
            fxPanel.setBackground(VIEWPORT_BG);
            fxPanel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            fxHost.add(fxPanel, BorderLayout.CENTER);
            fxHost.revalidate();
        }
        initialized = true;
        playPauseBtn.setKind(ControlKind.PAUSE);
        viewportCards.show(viewport, CARD_VIDEO);

        final JFXPanel targetPanel = fxPanel;
        final File playableFile = prepareSafeMediaFile(videoFile);
        final String mediaUri = playableFile.toURI().toASCIIString();
        Platform.runLater(() -> {
            if (disposed.get()) return;
            try {
                Platform.setImplicitExit(false);
                Media media = new Media(mediaUri);
                media.setOnError(() -> {
                    System.err.println("[WARN] Không đọc được video: " + media.getError());
                    SwingUtilities.invokeLater(this::showErrorState);
                });

                MediaPlayer mp = new MediaPlayer(media);
                mp.setMute(muted);
                mp.setOnError(() -> {
                    System.err.println("[WARN] Không phát được video: " + mp.getError());
                    SwingUtilities.invokeLater(this::showErrorState);
                });
                mp.totalDurationProperty().addListener((obs, oldDur, newDur) -> updateTotalDuration(newDur));
                mp.setOnReady(() -> {
                    updateTotalDuration(mp.getTotalDuration());
                    if (!disposed.get()) {
                        System.out.println("[INFO] Phát video: " + fileName);
                        mp.play();
                    }
                });
                mp.setOnPlaying(() -> {
                    atEnd = false;
                    playing = true;
                    SwingUtilities.invokeLater(() -> playPauseBtn.setKind(ControlKind.PAUSE));
                });
                mp.setOnPaused(() -> {
                    playing = false;
                    SwingUtilities.invokeLater(() -> playPauseBtn.setKind(ControlKind.PLAY));
                });
                mp.setOnEndOfMedia(() -> {
                    atEnd = true;
                    playing = false;
                    // stop() chứ không phải pause()+seek(ZERO): seek khi player còn ở trạng thái
                    // phát sẽ tự chạy lại clip, gây lặp vô hạn và icon kẹt ở "phát".
                    mp.stop();
                    SwingUtilities.invokeLater(() -> {
                        playPauseBtn.setKind(ControlKind.PLAY);
                        syncingSlider.set(true);
                        try {
                            seekSlider.setValue(0);
                        } finally {
                            syncingSlider.set(false);
                        }
                        timeLabel.setText("00:00 / " + formatTime(totalDurationMs));
                    });
                });
                mp.currentTimeProperty().addListener((obs, oldTime, newTime) -> {
                    if (newTime == null || totalDurationMs <= 0 || disposed.get()) return;
                    double curMs = newTime.toMillis();
                    int pos = (int) Math.max(0, Math.min(SLIDER_MAX, Math.round((curMs / totalDurationMs) * SLIDER_MAX)));
                    SwingUtilities.invokeLater(() -> {
                        if (disposed.get() || seekSlider.getValueIsAdjusting()) return;
                        syncingSlider.set(true);
                        try {
                            seekSlider.setValue(pos);
                        } finally {
                            syncingSlider.set(false);
                        }
                        timeLabel.setText(formatTime(curMs) + " / " + formatTime(totalDurationMs));
                    });
                });

                MediaView view = new MediaView(mp);
                view.setPreserveRatio(true);
                StackPane root = new StackPane(view);
                root.setStyle("-fx-background-color: #111827;");
                view.fitWidthProperty().bind(root.widthProperty());
                view.fitHeightProperty().bind(root.heightProperty());
                root.setOnMouseClicked(ev -> {
                    if (ev.getClickCount() >= 2 && !dialogMode) {
                        SwingUtilities.invokeLater(this::openFullDialog);
                    } else {
                        SwingUtilities.invokeLater(this::togglePlayPause);
                    }
                });

                Scene scene = new Scene(root, javafx.scene.paint.Color.web("#111827"));
                targetPanel.setScene(scene);

                if (disposed.get()) {
                    safeDisposePlayer(mp);
                    return;
                }
                mediaPlayer = mp;
            } catch (Throwable ex) {
                SwingUtilities.invokeLater(this::showErrorState);
            }
        });
    }

    private void updateTotalDuration(Duration total) {
        if (total == null || total.isUnknown() || total.isIndefinite() || disposed.get()) return;
        double totalMs = total.toMillis();
        if (totalMs <= 0) return;
        totalDurationMs = totalMs;
        SwingUtilities.invokeLater(() -> {
            if (disposed.get() || failed) return;
            seekSlider.setEnabled(true);
            double curMs = (seekSlider.getValue() / (double) SLIDER_MAX) * totalMs;
            timeLabel.setText(formatTime(curMs) + " / " + formatTime(totalMs));
        });
    }

    /** Phát ngay (dùng khi bubble vừa tải xong video và muốn người dùng xem luôn). */
    public void play() {
        if (disposed.get() || failed) return;
        // Bubble vừa được thêm vào chat có thể chưa kịp layout; chờ panel hiển thị
        // rồi mới khởi tạo MediaPlayer, tránh trường hợp player đứng ở khung xem trước.
        if (!isShowing() || getWidth() <= 0 || getHeight() <= 0) {
            if (playRetries++ < 40) {
                SwingUtilities.invokeLater(this::play);
            }
            return;
        }
        startPlayback();
    }

    private void togglePlayPause() {
        if (disposed.get() || failed) return;
        if (!initialized) {
            startPlayback();
            return;
        }
        resumeOrPause(!playing);
    }

    private void resumeOrPause(boolean shouldPlay) {
        MediaPlayer mp = mediaPlayer;
        if (mp == null || disposed.get()) return;
        boolean restart = shouldPlay && atEnd;
        Platform.runLater(() -> {
            if (disposed.get()) return;
            try {
                if (shouldPlay) {
                    if (restart) {
                        atEnd = false;
                        mp.seek(Duration.ZERO);
                    }
                    mp.play();
                } else {
                    mp.pause();
                }
            } catch (Throwable ignored) {
            }
        });
    }

    private void toggleMute() {
        muted = !muted;
        muteBtn.setKind(muted ? ControlKind.MUTE : ControlKind.VOLUME);
        MediaPlayer mp = mediaPlayer;
        if (mp != null && !disposed.get()) {
            boolean targetMute = muted;
            Platform.runLater(() -> {
                try {
                    mp.setMute(targetMute);
                } catch (Throwable ignored) {
                }
            });
        }
    }

    private void onSliderChanged() {
        if (syncingSlider.get() || totalDurationMs <= 0 || disposed.get()) return;
        double targetMs = (seekSlider.getValue() / (double) SLIDER_MAX) * totalDurationMs;
        timeLabel.setText(formatTime(targetMs) + " / " + formatTime(totalDurationMs));
        if (!seekSlider.getValueIsAdjusting()) {
            MediaPlayer mp = mediaPlayer;
            if (mp != null) {
                Platform.runLater(() -> {
                    try {
                        mp.seek(Duration.millis(targetMs));
                    } catch (Throwable ignored) {
                    }
                });
            }
        }
    }

    private void openFullDialog() {
        resumeOrPause(false);
        showFullPlayerDialog(this, videoFile, fileName, onDownloadClick, onOpenExternal);
    }

    /**
     * JavaFX GStreamer trên Windows lỗi ERROR_MEDIA_INVALID khi đường dẫn có khoảng trắng (%20) hoặc ký tự Unicode.
     * Nếu đường dẫn gốc có ký tự ngoài ASCII/khoảng trắng, tạo hard-link (0 byte, tức thì) hoặc bản sao trong MediaCache
     * với tên SHA-256 thuần ASCII trước khi đưa vào {@link Media}.
     */
    static File prepareSafeMediaFile(File src) {
        if (src == null || !src.isFile()) return src;
        String abs = src.getAbsolutePath();
        if (abs.matches("[A-Za-z0-9_.:\\\\/-]+")) {
            return src;
        }
        File safe = MediaCache.fileFor("local:" + abs + ":" + src.length() + ":" + src.lastModified(), src.getName());
        if (MediaCache.isUsable(safe, src.length())) {
            return safe;
        }
        try {
            Path srcPath = src.toPath();
            Path dstPath = safe.toPath();
            Files.createDirectories(dstPath.getParent());
            Files.deleteIfExists(dstPath);
            try {
                Files.createLink(dstPath, srcPath);
            } catch (IOException | UnsupportedOperationException linkUnsupported) {
                Files.copy(srcPath, dstPath, StandardCopyOption.REPLACE_EXISTING);
            }
            return safe;
        } catch (IOException ex) {
            return src;
        }
    }

    private void showErrorState() {
        if (disposed.get()) return;
        failed = true;
        playing = false;
        playPauseBtn.setKind(ControlKind.PLAY);
        playPauseBtn.setEnabled(false);
        seekSlider.setEnabled(false);
        MediaPlayer mp = mediaPlayer;
        mediaPlayer = null;
        if (mp != null) {
            Platform.runLater(() -> safeDisposePlayer(mp));
        }
        viewportCards.show(viewport, CARD_ERROR);
    }

    /** Giải phóng toàn bộ tài nguyên MediaPlayer (idempotent, an toàn gọi nhiều lần). */
    public void dispose() {
        if (!disposed.compareAndSet(false, true)) return;
        playing = false;
        MediaPlayer mp = mediaPlayer;
        mediaPlayer = null;
        if (mp != null) {
            Platform.runLater(() -> safeDisposePlayer(mp));
        }
    }

    private static void safeDisposePlayer(MediaPlayer mp) {
        try {
            mp.stop();
        } catch (Throwable ignored) {
        }
        try {
            mp.dispose();
        } catch (Throwable ignored) {
        }
    }

    /** Mở hộp thoại phát video kích thước lớn (800x500), tự phát và giải phóng MediaPlayer khi đóng / ESC. */
    public static void showFullPlayerDialog(Component parent, File videoFile, String title,
                                            Runnable onDownloadClick, Runnable onOpenExternal) {
        Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        String dialogTitle = (title != null && !title.isBlank())
                ? title
                : (videoFile != null ? videoFile.getName() : "Trình phát video");
        JDialog dialog = new JDialog(owner, dialogTitle, Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        dialog.setSize(800, 500);
        dialog.setMinimumSize(new Dimension(480, 320));
        dialog.setLocationRelativeTo(parent);
        dialog.getContentPane().setBackground(VIEWPORT_BG);
        dialog.setLayout(new BorderLayout());

        long size = (videoFile != null && videoFile.isFile()) ? videoFile.length() : 0L;
        VideoPlayerPane fullPane = new VideoPlayerPane(videoFile, dialogTitle, size,
                onDownloadClick, onOpenExternal, true);
        dialog.add(fullPane, BorderLayout.CENTER);

        dialog.getRootPane().registerKeyboardAction(
                e -> dialog.dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);

        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                fullPane.startPlayback();
            }

            @Override
            public void windowClosing(WindowEvent e) {
                fullPane.dispose();
            }

            @Override
            public void windowClosed(WindowEvent e) {
                fullPane.dispose();
            }
        });

        dialog.setVisible(true);
    }

    private static String formatTime(double millis) {
        long totalSec = Math.max(0L, (long) (millis / 1000.0));
        long mins = totalSec / 60;
        long secs = totalSec % 60;
        return String.format("%02d:%02d", mins, secs);
    }

    private static String formatFileSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
