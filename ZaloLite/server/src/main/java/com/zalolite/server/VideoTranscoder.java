package com.zalolite.server;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

/**
 * Chuẩn hóa video tải lên FileServer về định dạng MP4 (H.264 yuv420p + AAC)
 * để trình phát JavaFX Media trên mọi Client (Windows/Linux/macOS) đều xem trực tiếp được.
 * Nếu video đã đúng chuẩn H.264 + AAC hoặc máy chủ chưa cài FFmpeg, giữ nguyên tệp gốc.
 */
public class VideoTranscoder {
    private static final Set<String> VIDEO_EXTS = Set.of(
            ".mp4", ".mov", ".mkv", ".avi", ".webm", ".m4v", ".flv", ".wmv", ".3gp"
    );
    private static final long PROBE_TIMEOUT_SEC = 15;
    private static final long TRANSCODE_TIMEOUT_SEC = 120;
    private static final int MAX_LOG_BYTES = 4096;

    private final AtomicBoolean missingFfmpegWarned = new AtomicBoolean(false);
    private volatile String cachedFfmpegBin;
    private volatile boolean ffmpegResolved;

    public record Result(Path file, String storedName, long size, boolean transcoded) {
    }

    /** Kiểm tra tên tệp có thuộc định dạng video cần chuẩn hóa không. */
    public static boolean isVideoFileName(String name) {
        if (name == null || name.isBlank()) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        int dot = lower.lastIndexOf('.');
        return dot >= 0 && VIDEO_EXTS.contains(lower.substring(dot));
    }

    /** Đổi phần mở rộng của tên tệp thành .mp4. */
    public static String replaceExtensionWithMp4(String name) {
        if (name == null || name.isBlank()) return "video.mp4";
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        return base + ".mp4";
    }

    /**
     * Kiểm tra và chuẩn hóa video nếu cần. Luôn trả về tệp hợp lệ (fallback tệp gốc nếu lỗi).
     */
    public Result normalize(Path storageDir, Path uploadedFile, String storedName) throws IOException {
        long originalSize = Files.size(uploadedFile);
        if (!isVideoFileName(storedName)) {
            return new Result(uploadedFile, storedName, originalSize, false);
        }

        String ffmpeg = resolveFfmpeg();
        if (ffmpeg == null) {
            if (missingFfmpegWarned.compareAndSet(false, true)) {
                System.err.println("[WARN] Chưa tìm thấy ffmpeg trên máy chủ — giữ nguyên video gốc (video AV1/MKV/MOV có thể không phát trực tiếp được).");
            }
            return new Result(uploadedFile, storedName, originalSize, false);
        }

        String ffprobe = resolveFfprobe(ffmpeg);
        if (ffprobe != null && isAlreadyJavaFxCompatible(ffprobe, uploadedFile, storedName)) {
            return new Result(uploadedFile, storedName, originalSize, false);
        }

        String mp4Name = replaceExtensionWithMp4(storedName);
        Path finalTarget = storageDir.resolve(mp4Name).normalize();
        if (!finalTarget.startsWith(storageDir) || finalTarget.equals(storageDir)) {
            return new Result(uploadedFile, storedName, originalSize, false);
        }

        Path tmpOut = storageDir.resolve(mp4Name + ".transcoding.mp4").normalize();
        try {
            List<String> cmd = List.of(
                    ffmpeg, "-y", "-hide_banner", "-loglevel", "error",
                    "-i", uploadedFile.toString(),
                    "-map", "0:v:0", "-map", "0:a:0?",
                    "-c:v", "libx264", "-preset", "veryfast", "-crf", "23",
                    "-pix_fmt", "yuv420p",
                    "-c:a", "aac", "-b:a", "128k",
                    "-movflags", "+faststart",
                    tmpOut.toString()
            );
            ProcessRun run = runProcess(cmd, TRANSCODE_TIMEOUT_SEC);
            if (run.exitCode == 0 && Files.isRegularFile(tmpOut)) {
                long outSize = Files.size(tmpOut);
                if (outSize > 0 && outSize <= FileServer.MAX_FILE_SIZE) {
                    Files.move(tmpOut, finalTarget, StandardCopyOption.REPLACE_EXISTING);
                    if (!uploadedFile.equals(finalTarget)) {
                        Files.deleteIfExists(uploadedFile);
                    }
                    System.out.println("[INFO] Đã chuẩn hóa video -> MP4 (H.264/AAC): " + mp4Name
                            + " (" + originalSize + " -> " + outSize + " bytes)");
                    return new Result(finalTarget, mp4Name, outSize, true);
                }
            }
            System.err.println("[WARN] Chuẩn hóa video thất bại (exit=" + run.exitCode + "): " + run.output.trim());
            Files.deleteIfExists(tmpOut);
        } catch (Exception ex) {
            System.err.println("[WARN] Lỗi khi chuẩn hóa video: " + ex.getMessage());
            Files.deleteIfExists(tmpOut);
        }
        return new Result(uploadedFile, storedName, originalSize, false);
    }

    /** Trả true nếu là .mp4 có video H.264 8-bit (yuv420p) và audio AAC/MP3 (hoặc không có tiếng). */
    static boolean isJavaFxCompatibleProbeOutput(String storedName, String probeOutput) {
        if (storedName == null || !storedName.toLowerCase(Locale.ROOT).endsWith(".mp4")) {
            return false;
        }
        if (probeOutput == null || probeOutput.isBlank()) {
            return false;
        }
        boolean hasCompatibleVideo = false;
        for (String rawLine : probeOutput.split("\\R")) {
            String line = rawLine.trim();
            if (line.isEmpty()) continue;
            String type = null;
            String codec = null;
            String pixFmt = null;
            for (String part : line.split("\\|")) {
                int eq = part.indexOf('=');
                if (eq <= 0) continue;
                String k = part.substring(0, eq).trim();
                String v = part.substring(eq + 1).trim().toLowerCase(Locale.ROOT);
                switch (k) {
                    case "codec_type" -> type = v;
                    case "codec_name" -> codec = v;
                    case "pix_fmt" -> pixFmt = v;
                }
            }
            if ("video".equals(type)) {
                boolean h264 = "h264".equals(codec);
                boolean okPix = pixFmt == null || pixFmt.isEmpty()
                        || "yuv420p".equals(pixFmt) || "yuvj420p".equals(pixFmt);
                if (!h264 || !okPix) return false;
                hasCompatibleVideo = true;
            } else if ("audio".equals(type)) {
                if (!"aac".equals(codec) && !"mp3".equals(codec)) {
                    return false;
                }
            }
        }
        return hasCompatibleVideo;
    }

    private boolean isAlreadyJavaFxCompatible(String ffprobe, Path uploadedFile, String storedName) {
        if (!storedName.toLowerCase(Locale.ROOT).endsWith(".mp4")) {
            return false;
        }
        try {
            ProcessRun run = runProcess(List.of(
                    ffprobe, "-v", "error",
                    "-show_entries", "stream=codec_type,codec_name,pix_fmt",
                    "-of", "compact=p=0",
                    uploadedFile.toString()
            ), PROBE_TIMEOUT_SEC);
            return run.exitCode == 0 && isJavaFxCompatibleProbeOutput(storedName, run.output);
        } catch (Exception ignored) {
            return false;
        }
    }

    private String resolveFfmpeg() {
        if (ffmpegResolved) return cachedFfmpegBin;
        String override = System.getenv("ZALOLITE_FFMPEG");
        if (override != null && !override.isBlank() && canRun(override)) {
            cachedFfmpegBin = override;
            ffmpegResolved = true;
            return override;
        }
        if (canRun("ffmpeg")) {
            cachedFfmpegBin = "ffmpeg";
            ffmpegResolved = true;
            return "ffmpeg";
        }
        // Trên Windows, PATH của tiến trình hiện tại có thể chưa cập nhật sau khi cài bằng winget/choco.
        String localApp = System.getenv("LOCALAPPDATA");
        if (localApp != null && !localApp.isBlank()) {
            Path wingetLink = Path.of(localApp, "Microsoft", "WinGet", "Links", "ffmpeg.exe");
            if (Files.isRegularFile(wingetLink) && canRun(wingetLink.toString())) {
                cachedFfmpegBin = wingetLink.toString();
                ffmpegResolved = true;
                return cachedFfmpegBin;
            }
            Path wingetPkgs = Path.of(localApp, "Microsoft", "WinGet", "Packages");
            if (Files.isDirectory(wingetPkgs)) {
                try (Stream<Path> walk = Files.find(wingetPkgs, 5,
                        (p, attr) -> attr.isRegularFile() && p.getFileName().toString().equalsIgnoreCase("ffmpeg.exe"))) {
                    Path found = walk.findFirst().orElse(null);
                    if (found != null && canRun(found.toString())) {
                        cachedFfmpegBin = found.toString();
                        ffmpegResolved = true;
                        return cachedFfmpegBin;
                    }
                } catch (IOException ignored) {
                }
            }
        }
        Path choco = Path.of("C:\\ProgramData\\chocolatey\\bin\\ffmpeg.exe");
        if (Files.isRegularFile(choco) && canRun(choco.toString())) {
            cachedFfmpegBin = choco.toString();
            ffmpegResolved = true;
            return cachedFfmpegBin;
        }
        ffmpegResolved = true;
        return null;
    }

    private static String resolveFfprobe(String ffmpeg) {
        if ("ffmpeg".equals(ffmpeg)) {
            return canRun("ffprobe") ? "ffprobe" : null;
        }
        Path p = Path.of(ffmpeg);
        Path dir = p.getParent();
        if (dir == null) return null;
        String name = p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".exe")
                ? "ffprobe.exe" : "ffprobe";
        Path probe = dir.resolve(name);
        return Files.isRegularFile(probe) ? probe.toString() : null;
    }

    private static boolean canRun(String bin) {
        try {
            ProcessRun r = runProcess(List.of(bin, "-version"), 5);
            return r.exitCode == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private record ProcessRun(int exitCode, String output) {
    }

    private static ProcessRun runProcess(List<String> cmd, long timeoutSec) throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        Process p = pb.start();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Thread drainer = new Thread(() -> {
            byte[] buf = new byte[1024];
            try (InputStream is = p.getInputStream()) {
                int n;
                while ((n = is.read(buf)) != -1) {
                    if (out.size() < MAX_LOG_BYTES) {
                        out.write(buf, 0, Math.min(n, MAX_LOG_BYTES - out.size()));
                    }
                }
            } catch (IOException ignored) {
            }
        }, "ffmpeg-drain");
        drainer.setDaemon(true);
        drainer.start();

        boolean finished = p.waitFor(timeoutSec, TimeUnit.SECONDS);
        if (!finished) {
            p.destroyForcibly();
            drainer.join(1000);
            return new ProcessRun(-1, "Timeout sau " + timeoutSec + "s");
        }
        drainer.join(1000);
        return new ProcessRun(p.exitValue(), out.toString(StandardCharsets.UTF_8));
    }
}
