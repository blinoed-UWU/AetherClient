package dev.aetherclient.client.discord;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.ByteChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Pure Java 21 Discord IPC client.
 * Connects to Discord Unix Domain Sockets (native, Flatpak, Snap, /tmp) on Linux/macOS
 * or Windows Named Pipe (\\.\pipe\discord-ipc-0) with strict timeouts and clean shutdown.
 */
public final class DiscordIpcClient implements AutoCloseable {
    private static final String DEFAULT_CLIENT_ID = "1311091798826942504";

    private final String clientId;
    private final AtomicBoolean connected = new AtomicBoolean(false);
    private ByteChannel channel;
    private final long startTimestamp = System.currentTimeMillis();
    private long lastConnectAttempt = 0L;

    private static volatile ExecutorService ioExecutor = createExecutor();

    private static ExecutorService createExecutor() {
        return Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "Aether-DiscordIPC-IO");
            t.setDaemon(true);
            return t;
        });
    }

    public static synchronized void shutdownExecutor() {
        try {
            if (ioExecutor != null) {
                ioExecutor.shutdownNow();
            }
        } catch (Throwable ignored) {
        }
    }

    private static synchronized ExecutorService getExecutor() {
        if (ioExecutor == null || ioExecutor.isShutdown() || ioExecutor.isTerminated()) {
            ioExecutor = createExecutor();
        }
        return ioExecutor;
    }

    public DiscordIpcClient() {
        this(DEFAULT_CLIENT_ID);
    }

    public DiscordIpcClient(String clientId) {
        this.clientId = clientId;
    }

    public synchronized boolean connect() {
        if (connected.get()) return true;

        long now = System.currentTimeMillis();
        if (now - lastConnectAttempt < 8000L) {
            return false;
        }
        lastConnectAttempt = now;

        Future<Boolean> future = getExecutor().submit(() -> {
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            if (os.contains("win")) {
                return connectWindows();
            }
            return connectUnix();
        });

        try {
            return future.get(1500, TimeUnit.MILLISECONDS);
        } catch (Throwable ignored) {
            future.cancel(true);
            closeQuietly();
            return false;
        }
    }

    private boolean connectUnix() {
        List<Path> dirs = new ArrayList<>();
        String xdg = System.getenv("XDG_RUNTIME_DIR");
        if (xdg != null && !xdg.isBlank()) {
            Path rt = Paths.get(xdg);
            dirs.add(rt);
            dirs.add(rt.resolve("app/com.discordapp.Discord"));
            dirs.add(rt.resolve("app/com.discordapp.DiscordCanary"));
            dirs.add(rt.resolve("snap.discord"));
        }
        String tmpDir = System.getenv("TMPDIR");
        if (tmpDir != null && !tmpDir.isBlank()) {
            dirs.add(Paths.get(tmpDir));
        }
        dirs.add(Paths.get("/tmp"));

        for (Path dir : dirs) {
            for (int i = 0; i < 10; i++) {
                Path sockPath = dir.resolve("discord-ipc-" + i);
                if (!Files.exists(sockPath)) continue;
                try {
                    UnixDomainSocketAddress address = UnixDomainSocketAddress.of(sockPath);
                    SocketChannel sc = SocketChannel.open(StandardProtocolFamily.UNIX);
                    sc.connect(address);
                    this.channel = sc;

                    JsonObject hs = new JsonObject();
                    hs.addProperty("v", 1);
                    hs.addProperty("client_id", clientId);
                    sendPacket(0, hs.toString());

                    byte[] reply = readPacket();
                    if (reply != null) {
                        connected.set(true);
                        return true;
                    }
                } catch (Throwable ignored) {
                    closeQuietly();
                }
            }
        }
        return false;
    }

    private boolean connectWindows() {
        for (int i = 0; i < 10; i++) {
            File pipeFile = new File("\\\\.\\pipe\\discord-ipc-" + i);
            if (!pipeFile.exists()) continue;
            try {
                RandomAccessFile raf = new RandomAccessFile(pipeFile, "rw");
                this.channel = raf.getChannel();

                JsonObject hs = new JsonObject();
                hs.addProperty("v", 1);
                hs.addProperty("client_id", clientId);
                sendPacket(0, hs.toString());

                byte[] reply = readPacket();
                if (reply != null) {
                    connected.set(true);
                    return true;
                }
            } catch (Throwable ignored) {
                closeQuietly();
            }
        }
        return false;
    }

    public synchronized void updatePresence(String details, String state, String serverIp) {
        if (!connected.get() && !connect()) {
            return;
        }
        try {
            JsonObject activity = new JsonObject();
            if (details != null && !details.isBlank()) {
                activity.addProperty("details", details);
            }
            if (state != null && !state.isBlank()) {
                activity.addProperty("state", state);
            }

            JsonObject timestamps = new JsonObject();
            timestamps.addProperty("start", startTimestamp);
            activity.add("timestamps", timestamps);

            JsonObject assets = new JsonObject();
            assets.addProperty("large_image", "aether");
            assets.addProperty("large_text", "AetherClient 1.21.11");
            assets.addProperty("small_image", "tg");
            assets.addProperty("small_text", "@shadowwtls");
            activity.add("assets", assets);

            JsonArray buttons = new JsonArray();
            JsonObject tgBtn = new JsonObject();
            tgBtn.addProperty("label", "Telegram Канал");
            tgBtn.addProperty("url", "https://t.me/shadowwtls");
            buttons.add(tgBtn);
            activity.add("buttons", buttons);

            JsonObject args = new JsonObject();
            args.addProperty("pid", (int) ProcessHandle.current().pid());
            args.add("activity", activity);

            JsonObject root = new JsonObject();
            root.addProperty("cmd", "SET_ACTIVITY");
            root.add("args", args);
            root.addProperty("nonce", String.valueOf(System.nanoTime()));

            sendPacket(1, root.toString());
            drainReplyQuietly();
        } catch (Throwable ignored) {
            connected.set(false);
            closeQuietly();
        }
    }

    public synchronized void clearPresence() {
        if (!connected.get() || channel == null) return;
        try {
            JsonObject args = new JsonObject();
            args.addProperty("pid", (int) ProcessHandle.current().pid());
            JsonObject root = new JsonObject();
            root.addProperty("cmd", "SET_ACTIVITY");
            root.add("args", args);
            root.addProperty("nonce", String.valueOf(System.nanoTime()));
            sendPacket(1, root.toString());
            drainReplyQuietly();
        } catch (Throwable ignored) {
        }
    }

    private void drainReplyQuietly() {
        if (!(channel instanceof SocketChannel sc)) return;
        try {
            sc.configureBlocking(false);
            try {
                ByteBuffer sink = ByteBuffer.allocate(2048);
                while (sc.read(sink) > 0) {
                    sink.clear();
                }
            } finally {
                sc.configureBlocking(true);
            }
        } catch (Throwable ignored) {
        }
    }

    private void sendPacket(int op, String json) throws IOException {
        if (channel == null || !channel.isOpen()) throw new IOException("Channel closed");
        byte[] payload = json.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buf = ByteBuffer.allocate(8 + payload.length).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(op);
        buf.putInt(payload.length);
        buf.put(payload);
        buf.flip();
        while (buf.hasRemaining()) {
            channel.write(buf);
        }
    }

    private byte[] readPacket() throws IOException {
        if (channel == null || !channel.isOpen()) return null;
        ByteBuffer header = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
        while (header.hasRemaining()) {
            int read = channel.read(header);
            if (read == -1) return null;
        }
        header.flip();
        header.getInt(); // op
        int length = header.getInt();
        if (length < 0 || length > 65536) return null;

        ByteBuffer body = ByteBuffer.allocate(length);
        while (body.hasRemaining()) {
            int read = channel.read(body);
            if (read == -1) return null;
        }
        return body.array();
    }

    public boolean isConnected() {
        return connected.get();
    }

    private void closeQuietly() {
        try {
            if (channel != null) {
                channel.close();
            }
        } catch (Throwable ignored) {
        }
        channel = null;
    }

    @Override
    public synchronized void close() {
        if (connected.get() && channel != null && channel.isOpen()) {
            clearPresence();
            try {
                sendPacket(2, "{}"); // Clean Discord IPC CLOSE frame
            } catch (Throwable ignored) {
            }
        }
        connected.set(false);
        closeQuietly();
    }
}
