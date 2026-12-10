package com.zalolite.client;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/**
 * Thư mục đệm media bền vững của client.
 *
 * <p>Trước đây file P2P nằm trong {@code %TEMP%/zalolite-cache} và chỉ được ánh xạ bằng
 * một {@code Map} trong RAM. Sau khi khởi động lại ứng dụng, video vẫn còn trên đĩa nhưng
 * không còn cách nào tìm lại. Lớp này đặt tên file theo chính {@code serverPath} (đã được
 * server cấp UUID duy nhất) để lần mở sau chỉ cần kiểm tra file tồn tại là phát được ngay,
 * không phụ thuộc map trong RAM và không bị trùng tên giữa hai video cùng tên.</p>
 */
public final class MediaCache {
    private static final Path ROOT = Path.of(
            System.getProperty("user.home"), ".zalolite", "media").toAbsolutePath().normalize();

    private MediaCache() {
    }

    /** Thư mục media bền vững, được tạo nếu chưa có. */
    public static Path directory() {
        try {
            Files.createDirectories(ROOT);
        } catch (IOException ignored) {
            // Nếu không tạo được, các hàm bên dưới sẽ trả về đường dẫn và lỗi được báo khi ghi.
        }
        return ROOT;
    }

    /**
     * Đường dẫn đệm xác định cho một file server. Dùng SHA-256 để tránh mọi ký tự lạ
     * trong {@code serverPath}, chỉ giữ phần mở rộng an toàn để hệ điều hành/JavaFX nhận đúng codec.
     */
    public static File fileFor(String serverPath, String originalName) {
        return fileFor(directory(), serverPath, originalName);
    }

    /** Biến thể cho phép chỉ định thư mục gốc (dùng trong test và P2pTransfer để cô lập cache). */
    public static File fileFor(Path root, String serverPath, String originalName) {
        String id = serverPath == null ? "" : serverPath;
        String ext = safeExtension(originalName);
        if (ext.isEmpty()) ext = safeExtension(serverPath);
        try {
            Files.createDirectories(root);
        } catch (IOException ignored) {
            // Lỗi tạo thư mục sẽ được báo khi ghi file.
        }
        return root.resolve(sha256(id) + ext).toFile();
    }

    /** Kiểm tra file đệm còn đúng dung lượng kỳ vọng (nếu có) trước khi dùng lại. */
    public static boolean isUsable(File file, long expectedSize) {
        return file != null && file.isFile()
                && (expectedSize <= 0 || file.length() == expectedSize);
    }

    /** Đưa file tạm về đích; ưu tiên move nguyên tử, fallback copy nếu ổ đĩa không hỗ trợ. */
    public static void commit(Path part, File dest) throws IOException {
        Files.createDirectories(dest.toPath().getParent());
        try {
            Files.move(part, dest.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException atomicUnsupported) {
            Files.move(part, dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String safeExtension(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return "";
        String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!ext.matches("[a-z0-9]{1,8}")) return "";
        return "." + ext;
    }

    private static String sha256(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 luôn có trong mọi JRE; đây chỉ là nhánh phòng thủ.
            return Integer.toHexString(value.hashCode());
        }
    }
}
