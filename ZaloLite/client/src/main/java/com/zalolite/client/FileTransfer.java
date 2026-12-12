package com.zalolite.client;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;

/**
 * [CỔNG/GIAO THỨC] Client truyền tải file nhị phân thuần TCP tới FileServer (mặc định cổng 9001).
 * Tách riêng khỏi kênh chat TLS (:9000) để gửi/tải ảnh, video, voice WAV, tài liệu tối đa 100MB
 * theo từng khối 8KB (streaming) mà không làm nghẽn tin nhắn text, có callback báo tiến độ.
 */
public final class FileTransfer {
    public interface ProgressListener {
        void onProgress(long transferred, long total);
    }

    /** Kết quả sau khi tải lên FileServer (bao gồm dung lượng thực tế và cờ đã chuẩn hóa video). */
    public record UploadResult(String fileId, long fileSize, boolean transcoded) {
    }

    public static final long MAX_FILE_SIZE = 100L * 1024 * 1024;
    private static final int BUFFER_SIZE = 8192;
    private static final int CONNECT_TIMEOUT_MS = 5_000;
    private static final int READ_TIMEOUT_MS = 30_000;
    /** Timeout chờ Server hoàn tất chuẩn hóa video (FFmpeg) sau khi client đã gửi đủ byte. */
    private static final int TRANSCODE_READ_TIMEOUT_MS = 180_000;

    private FileTransfer() {
    }

    /**
     * [GỬI] Tải file lên FileServer (TCP cổng 9001) và trả về {@code fileId} do server cấp.
     * Giao thức nhị phân:
     *  Client gửi: UTF("UPLOAD") -> UTF(tên file) -> Long(kích thước)
     *  Server trả: UTF("OK") hoặc UTF("ERR") + thông báo lỗi
     *  Client gửi: luồng byte dữ liệu file theo từng chunk 8KB
     *  Server trả: UTF("DONE") -> UTF(fileId)
     */
    public static String upload(String host, int port, File file, ProgressListener listener) throws IOException {
        return uploadWithMeta(host, port, file, listener).fileId();
    }

    /**
     * [GỬI] Tải file lên FileServer theo giao thức UPLOAD2 để nhận kèm dung lượng cuối cùng
     * và cờ {@code transcoded} (khi server tự chuẩn hóa video sang MP4 H.264/AAC).
     */
    public static UploadResult uploadWithMeta(String host, int port, File file, ProgressListener listener) throws IOException {
        try {
            return doUpload(host, port, file, listener, true);
        } catch (UnsupportedUploadV2Exception fallback) {
            return doUpload(host, port, file, listener, false);
        }
    }

    private static final class UnsupportedUploadV2Exception extends IOException {
        UnsupportedUploadV2Exception(String msg) { super(msg); }
    }

    private static UploadResult doUpload(String host, int port, File file, ProgressListener listener, boolean v2) throws IOException {
        if (file == null || !file.isFile()) {
            throw new IOException("File không tồn tại");
        }
        long size = file.length();
        if (size <= 0 || size > MAX_FILE_SIZE) {
            throw new IOException("File vượt quá giới hạn 100MB hoặc rỗng");
        }

        // [CỔNG/GIAO THỨC] Mở TCP Socket tới FileServer (host:9001)
        try (Socket socket = connect(host, port);
             DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream(), BUFFER_SIZE));
             DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream(), BUFFER_SIZE))) {

            // [GỬI] Gửi header lệnh UPLOAD2 (hoặc UPLOAD khi fallback server cũ) kèm tên file và kích thước
            out.writeUTF(v2 ? "UPLOAD2" : "UPLOAD");
            out.writeUTF(file.getName());
            out.writeLong(size);
            out.flush();

            // [NHẬN] Chờ server xác nhận "OK" trước khi đẩy dữ liệu nhị phân
            String status = in.readUTF();
            if (!"OK".equals(status)) {
                String err = in.readUTF();
                if (v2 && "Lệnh không hợp lệ".equals(err)) {
                    throw new UnsupportedUploadV2Exception(err);
                }
                throw new IOException(err);
            }

            // [GỬI] Đọc file từ đĩa và gửi từng khối 8KB qua TCP, cập nhật tiến độ
            byte[] buf = new byte[BUFFER_SIZE];
            long transferred = 0;
            try (InputStream fis = new BufferedInputStream(new FileInputStream(file), BUFFER_SIZE)) {
                int n;
                while ((n = fis.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    transferred += n;
                    if (listener != null) {
                        listener.onProgress(transferred, size);
                    }
                }
            }
            out.flush();

            // [NHẬN] Nới timeout khi chờ server chuẩn hóa video xong rồi đọc DONE2 + metadata
            socket.setSoTimeout(TRANSCODE_READ_TIMEOUT_MS);
            String done = in.readUTF();
            if ("DONE2".equals(done)) {
                String fileId = in.readUTF();
                long storedSize = in.readLong();
                boolean transcoded = in.readBoolean();
                return new UploadResult(fileId, storedSize, transcoded);
            }
            if ("DONE".equals(done)) {
                return new UploadResult(in.readUTF(), size, false);
            }
            throw new IOException("Lỗi hoàn tất tải lên: " + done);
        }
    }

    /**
     * [NHẬN] Tải file từ FileServer (TCP cổng 9001) theo {@code fileId} và lưu ra {@code dest}.
     * Giao thức nhị phân:
     *  Client gửi: UTF("DOWNLOAD") -> UTF(fileId)
     *  Server trả: UTF("OK") -> Long(size) -> luồng byte đúng {@code size} byte
     */
    public static File download(String host, int port, String fileId, File dest, ProgressListener listener) throws IOException {
        if (fileId == null || fileId.isBlank()) {
            throw new IOException("Mã file không hợp lệ");
        }
        if (dest == null) {
            throw new IOException("Đường dẫn lưu không hợp lệ");
        }

        // [CỔNG/GIAO THỨC] Mở TCP Socket tới FileServer (host:9001)
        try (Socket socket = connect(host, port);
             DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream(), BUFFER_SIZE));
             DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream(), BUFFER_SIZE))) {

            // [GỬI] Gửi yêu cầu DOWNLOAD kèm mã fileId
            out.writeUTF("DOWNLOAD");
            out.writeUTF(fileId);
            out.flush();

            // [NHẬN] Đọc trạng thái phản hồi "OK" và kích thước file từ server
            String status = in.readUTF();
            if (!"OK".equals(status)) {
                throw new IOException(in.readUTF());
            }

            long size = in.readLong();
            if (size < 0 || size > MAX_FILE_SIZE) {
                throw new IOException("Kích thước file không hợp lệ");
            }

            File parent = dest.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }

            // [NHẬN] Ghi vào file .part duy nhất rồi move nguyên tử, tránh đọc file dở hoặc hai lượt tải ghi đè nhau
            File partDir = parent != null ? parent : new File(".");
            File part = java.nio.file.Files.createTempFile(
                    partDir.toPath(), "zalolite-", ".part").toFile();
            byte[] buf = new byte[BUFFER_SIZE];
            long transferred = 0;
            boolean completed = false;
            try (OutputStream fos = new BufferedOutputStream(new FileOutputStream(part), BUFFER_SIZE)) {
                while (transferred < size) {
                    int toRead = (int) Math.min(buf.length, size - transferred);
                    int n = in.read(buf, 0, toRead);
                    if (n == -1) {
                        throw new EOFException("Kết nối bị ngắt trước khi tải xong");
                    }
                    fos.write(buf, 0, n);
                    transferred += n;
                    if (listener != null) {
                        listener.onProgress(transferred, size);
                    }
                }
                completed = true;
            } finally {
                if (!completed) {
                    part.delete();
                }
            }
            try {
                MediaCache.commit(part.toPath(), dest);
            } catch (IOException e) {
                part.delete();
                throw e;
            }
            return dest;
        }
    }

    /**
     * Tạo đường dẫn file cache bền vững cho một fileId server.
     * Tên file được băm SHA-256 từ fileId nên không trùng khi hai video cùng tên,
     * và vẫn tìm lại được sau khi khởi động lại client.
     */
    public static File cacheFile(String fileId, String originalName) {
        return MediaCache.fileFor(fileId, originalName);
    }

    /** [CỔNG/GIAO THỨC] Tạo TCP Socket thuần tới FileServer (cổng 9001) với connect/read timeout. */
    private static Socket connect(String host, int port) throws IOException {
        Socket socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
        socket.setSoTimeout(READ_TIMEOUT_MS);
        return socket;
    }

    /** Làm sạch tên file để tránh ký tự đặc biệt và tấn công Path Traversal (".."). */
    private static String sanitize(String s) {
        if (s == null || s.isBlank()) return "";
        String clean = s.trim()
                .replace("..", "_")
                .replaceAll("[^a-zA-Z0-9._-]", "_");
        return clean.length() > 120 ? clean.substring(clean.length() - 120) : clean;
    }
}
