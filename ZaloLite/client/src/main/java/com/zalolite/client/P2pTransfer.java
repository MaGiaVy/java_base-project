package com.zalolite.client;

import com.zalolite.common.Message;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * [CỔNG/GIAO THỨC] Truyền file trực tiếp ngang hàng (Peer-to-Peer) giữa 2 client qua TCP Socket.
 * - Phía nhận: mở {@link ServerSocket}(0) trên cổng TCP ngẫu nhiên của hệ điều hành, rồi báo cổng này
 *   lên server bằng gói {@code P2P_REGISTER}.
 * - Phía gửi: hỏi IP + cổng P2P của đối phương qua server ({@code P2P_LOOKUP}), sau đó kết nối TCP
 *   trực tiếp ({@link #sendDirect}) với timeout 3s. Đây chỉ là đường tăng tốc: ChatPanel đã upload
 *   bản canonical lên FileServer (:9001) trước, nên P2P lỗi/khác mạng không làm mất file.
 *
 * <p>Giao thức {@code P2P_FILE2} mang thêm {@code transferId} và {@code serverPath}. Nhờ đó file nhận
 * được lưu vào {@link MediaCache} theo đúng fileId canonical của server: mở lại ứng dụng vẫn phát được,
 * hai video cùng tên không ghi đè nhau, và nếu P2P thất bại thì client tải bản server thay vì mất file.</p>
 */
public class P2pTransfer {
    public static final int CONNECT_TIMEOUT_MS = 3000;
    public static final int READ_TIMEOUT_MS = 30000;
    public static final long MAX_FILE_SIZE = 100L * 1024 * 1024;

    private static final int BUFFER_SIZE = 8192;
    private static final String HEADER_MAGIC = "P2P_FILE";
    private static final String HEADER_MAGIC_V2 = "P2P_FILE2";

    public interface ProgressListener {
        void onProgress(long transferred, long total);
    }

    public record ReceivedP2pFile(
            long convId,
            long senderId,
            String kind,
            File savedFile,
            String fileName,
            long fileSize,
            int durationSec,
            String transferId,
            String serverPath) {}

    private final Path cacheDir;
    private final Consumer<ReceivedP2pFile> onReceived;
    private ServerSocket serverSocket;
    private ExecutorService pool;

    public P2pTransfer(Path cacheDir, Consumer<ReceivedP2pFile> onReceived) {
        this.cacheDir = cacheDir.toAbsolutePath().normalize();
        this.onReceived = onReceived;
    }

    public P2pTransfer(Consumer<ReceivedP2pFile> onReceived) {
        this(MediaCache.directory(), onReceived);
    }

    /**
     * [CỔNG/GIAO THỨC] Mở ServerSocket(0) (cổng TCP tạm do OS cấp) để lắng nghe file P2P đến
     * và khởi chạy luồng chấp nhận kết nối {@link #acceptLoop(ServerSocket)}.
     */
    public synchronized void start() throws IOException {
        if (serverSocket != null && !serverSocket.isClosed()) {
            return;
        }
        Files.createDirectories(cacheDir);
        // [CỔNG/GIAO THỨC] Bind cổng TCP ngẫu nhiên (0 = OS tự chọn cổng trống)
        serverSocket = new ServerSocket(0);
        pool = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "zalolite-p2p");
            t.setDaemon(true);
            return t;
        });
        ServerSocket ss = serverSocket;
        pool.submit(() -> acceptLoop(ss));
    }

    /** Trả về số cổng TCP cục bộ đang lắng nghe P2P (để client đăng ký lên server). */
    public synchronized int getListenPort() {
        return serverSocket != null ? serverSocket.getLocalPort() : -1;
    }

    /** Dừng ServerSocket lắng nghe P2P và giải phóng thread pool. */
    public synchronized void stop() {
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
            serverSocket = null;
        }
        if (pool != null) {
            pool.shutdownNow();
            pool = null;
        }
    }

    /** [NHẬN] Vòng lặp accept() các kết nối TCP P2P đến, mỗi peer xử lý trên một luồng riêng. */
    private void acceptLoop(ServerSocket ss) {
        while (!ss.isClosed()) {
            try {
                Socket client = ss.accept();
                ExecutorService currentPool = this.pool;
                if (currentPool != null && !currentPool.isShutdown()) {
                    currentPool.submit(() -> handleIncoming(client));
                } else {
                    client.close();
                }
            } catch (IOException e) {
                if (ss.isClosed()) {
                    break;
                }
            }
        }
    }

    /**
     * [NHẬN] Xử lý 1 phiên nhận file P2P trực tiếp từ peer khác:
     * Đọc magic + metadata (convId, senderId, kind, fileName, size, durationSec, transferId, serverPath),
     * gửi ACK "OK", đọc từng khối 8KB ghi vào thư mục cache, gọi callback {@code onReceived},
     * rồi gửi xác nhận "DONE".
     */
    private void handleIncoming(Socket socket) {
        Path part = null;
        Path destination = null;
        try (socket) {
            socket.setSoTimeout(READ_TIMEOUT_MS);
            DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream(), BUFFER_SIZE));
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream(), BUFFER_SIZE));

            // [NHẬN] Kiểm tra chuỗi nhận diện giao thức P2P (hỗ trợ cả bản cũ P2P_FILE để test/backward-compat)
            String magic = in.readUTF();
            boolean canonical = HEADER_MAGIC_V2.equals(magic);
            if (!canonical && !HEADER_MAGIC.equals(magic)) {
                out.writeUTF("ERR");
                out.flush();
                return;
            }

            // [NHẬN] Đọc metadata của file gửi đến
            long convId = in.readLong();
            long senderId = in.readLong();
            String kind = in.readUTF();
            String rawFileName = in.readUTF();
            long size = in.readLong();
            int durationSec = in.readInt();
            String transferId = null;
            String serverPath = null;
            if (canonical) {
                transferId = in.readUTF();
                serverPath = in.readUTF();
            }

            boolean validKind = Message.KIND_IMAGE.equals(kind) || Message.KIND_FILE.equals(kind)
                    || Message.KIND_VIDEO.equals(kind) || Message.KIND_AUDIO.equals(kind);
            if (size <= 0 || size > MAX_FILE_SIZE || convId <= 0 || senderId <= 0
                    || !validKind || durationSec < 0 || durationSec > 86_400) {
                out.writeUTF("ERR");
                out.flush();
                return;
            }

            // Làm sạch tên file và kiểm tra chống Path Traversal để chắc chắn ghi trong cacheDir
            String cleanName = sanitizeFileName(rawFileName);
            Files.createDirectories(cacheDir);
            if (canonical && serverPath != null && !serverPath.isBlank()) {
                if (!isSafeServerPath(serverPath)) {
                    out.writeUTF("ERR");
                    out.flush();
                    return;
                }
                destination = MediaCache.fileFor(cacheDir, serverPath, cleanName).toPath().toAbsolutePath().normalize();
                Files.createDirectories(destination.getParent());
                // Không ghi đè bản đã có: chặn cache poisoning khi kẻ tấn công biết serverPath.
                if (Files.exists(destination)) {
                    out.writeUTF("ERR");
                    out.flush();
                    return;
                }
            } else {
                destination = cacheDir.resolve("p2p_" + UUID.randomUUID() + "_" + cleanName).normalize();
                if (!destination.startsWith(cacheDir) || !cacheDir.equals(destination.getParent())) {
                    destination = null;
                    out.writeUTF("ERR");
                    out.flush();
                    return;
                }
            }
            // File tạm duy nhất cùng thư mục đích; chỉ commit khi nhận đủ byte.
            part = Files.createTempFile(destination.getParent(), "zalolite-", ".part");

            // [GỬI] Báo "OK" cho peer bắt đầu truyền nội dung file
            out.writeUTF("OK");
            out.flush();

            // [NHẬN] Đọc luồng byte theo từng chunk 8KB ghi ra file cục bộ
            byte[] buf = new byte[BUFFER_SIZE];
            long remaining = size;
            try (OutputStream fileOut = new BufferedOutputStream(Files.newOutputStream(part), BUFFER_SIZE)) {
                while (remaining > 0) {
                    int n = in.read(buf, 0, (int) Math.min(buf.length, remaining));
                    if (n == -1) {
                        throw new EOFException("Unexpected EOF during P2P receive");
                    }
                    fileOut.write(buf, 0, n);
                    remaining -= n;
                }
            }

            // [XỬ LÝ] Move nguyên tử sang tên đích; nếu lỗi thì file .part được dọn ở catch.
            try {
                Files.move(part, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicUnsupported) {
                Files.move(part, destination, StandardCopyOption.REPLACE_EXISTING);
            }
            part = null;

            // [PUSH -> UI] Thông báo cho MainFrame đã nhận xong file P2P để hiển thị ngay vào khung chat
            if (onReceived != null) {
                onReceived.accept(new ReceivedP2pFile(
                        convId, senderId, kind, destination.toFile(), cleanName, size, durationSec,
                        transferId, serverPath));
            }

            // [GỬI] Gửi xác nhận "DONE" cho bên gửi
            out.writeUTF("DONE");
            out.flush();
        } catch (IOException e) {
            if (part != null) {
                try {
                    Files.deleteIfExists(part);
                } catch (IOException ignored) {
                }
            }
        }
    }

    /** Chỉ chấp nhận fileId do FileServer sinh (UUID_tên), không chứa đường dẫn hay ký tự điều khiển. */
    static boolean isSafeServerPath(String serverPath) {
        if (serverPath == null || serverPath.isBlank() || serverPath.length() > 300) return false;
        return !serverPath.contains("..") && !serverPath.contains("/") && !serverPath.contains("\\")
                && serverPath.indexOf('\0') < 0 && serverPath.indexOf('\n') < 0 && serverPath.indexOf('\r') < 0;
    }

    /** Làm sạch tên file P2P nhận được (bỏ đường dẫn, ký tự lạ, ".."). */
    public static String sanitizeFileName(String raw) {
        if (raw == null || raw.isBlank()) {
            return "file.bin";
        }
        String normalized = raw.replace('\\', '/');
        int slash = normalized.lastIndexOf('/');
        String base = slash >= 0 ? normalized.substring(slash + 1) : normalized;
        base = base.replaceAll("[^a-zA-Z0-9._-]", "_");
        base = base.replaceAll("\\.{2,}", "_");
        base = base.replaceAll("^\\.+", "");
        if (base.isEmpty() || ".".equals(base) || "..".equals(base)) {
            return "file.bin";
        }
        return base.length() > 120 ? base.substring(base.length() - 120) : base;
    }

    /** Gửi kiểu cũ (không có serverPath) — giữ lại để test và tương thích. */
    public static void sendDirect(
            String ip,
            int port,
            long convId,
            long senderId,
            String kind,
            File file,
            int durationSec,
            ProgressListener listener) throws IOException {
        sendDirect(ip, port, convId, senderId, kind, file, durationSec, null, null, listener);
    }

    /**
     * [GỬI] Kết nối TCP trực tiếp tới IP:port P2P của người nhận và truyền file.
     * Khi có {@code serverPath}, dùng giao thức P2P_FILE2 để người nhận lưu file vào cache bền vững
     * theo đúng fileId canonical của server; nếu P2P lỗi, người nhận vẫn tải được bản server.
     *
     * Quy trình: gửi magic + metadata -> chờ "OK" -> stream file 8KB/chunk -> chờ "DONE".
     */
    public static void sendDirect(
            String ip,
            int port,
            long convId,
            long senderId,
            String kind,
            File file,
            int durationSec,
            String transferId,
            String serverPath,
            ProgressListener listener) throws IOException {
        if (file == null || !file.isFile()) {
            throw new IOException("File does not exist: " + file);
        }
        long size = file.length();
        if (size <= 0 || size > MAX_FILE_SIZE) {
            throw new IOException("Invalid file size: " + size);
        }
        boolean canonical = serverPath != null && !serverPath.isBlank();
        if (canonical && !isSafeServerPath(serverPath)) {
            throw new IOException("Invalid server file id");
        }
        String txId = transferId == null || transferId.isBlank() ? UUID.randomUUID().toString() : transferId;

        // [CỔNG/GIAO THỨC] Mở TCP Socket trực tiếp tới IP:port lắng nghe của peer nhận (timeout 3s)
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(ip, port), CONNECT_TIMEOUT_MS);
            socket.setSoTimeout(READ_TIMEOUT_MS);

            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream(), BUFFER_SIZE));
            DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream(), BUFFER_SIZE));

            // [GỬI] Gửi header magic và metadata của file tới peer
            out.writeUTF(canonical ? HEADER_MAGIC_V2 : HEADER_MAGIC);
            out.writeLong(convId);
            out.writeLong(senderId);
            out.writeUTF(kind != null ? kind : "FILE");
            out.writeUTF(file.getName());
            out.writeLong(size);
            out.writeInt(durationSec);
            if (canonical) {
                out.writeUTF(txId);
                out.writeUTF(serverPath);
            }
            out.flush();

            // [NHẬN] Chờ peer trả lời "OK"
            String ack = in.readUTF();
            if (!"OK".equals(ack)) {
                throw new IOException("P2P receiver rejected transfer: " + ack);
            }

            // [GỬI] Đọc file cục bộ và đẩy từng khối 8KB trực tiếp sang peer
            byte[] buf = new byte[BUFFER_SIZE];
            long transferred = 0;
            try (FileInputStream fileIn = new FileInputStream(file)) {
                int n;
                while (transferred < size && (n = fileIn.read(buf, 0, (int) Math.min(buf.length, size - transferred))) != -1) {
                    out.write(buf, 0, n);
                    transferred += n;
                    if (listener != null) {
                        listener.onProgress(transferred, size);
                    }
                }
            }
            if (transferred != size) {
                throw new EOFException("File truncated during send: " + transferred + " / " + size);
            }
            out.flush();

            // [NHẬN] Chờ peer xác nhận "DONE" sau khi ghi xong toàn bộ file
            String done = in.readUTF();
            if (!"DONE".equals(done)) {
                throw new IOException("P2P receiver did not confirm completion: " + done);
            }
        }
    }
}
