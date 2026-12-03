package com.gathin.tvhome;

import android.content.Context;
import android.graphics.BitmapFactory;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A tiny web server that lives only while the "My wallpapers" dialog is open. The dialog shows its address as a QR
 * code; a phone on the same Wi-Fi opens it, picks photos and sends them here, each added to the wallpaper library.
 * The address carries a random code, so nothing else on the network can push a picture; each picture is at most
 * {@link #LIBRARY_BYTES} bytes and must decode as an image.
 */
final class PhoneUploadServer {
    private static final int[] PORTS = {8686, 8687, 8688, 8689, 0};
    /** A rejected request's body is read and dropped up to this much, so the phone sees the answer, not a reset. */
    private static final long DRAIN_MAX = 64L * 1024 * 1024;

    interface Listener {
        /** From a server thread: a picture was saved to the library. */
        void onUploaded();
    }

    /** Every picture is added to this folder (up to {@link #LIBRARY_MAX} of them). */
    private final File library;
    private final Context context;
    static final int LIBRARY_MAX = 100;
    private static final long LIBRARY_BYTES = 10L * 1024 * 1024;   // what WallpaperRotation.images accepts
    private final Listener listener;
    private final String token;
    private ServerSocket server;
    private volatile boolean running;
    private final AtomicInteger counter = new AtomicInteger();
    /**
     * One thread per connection. Phone browsers open spare connections that sit idle until they time out; served one
     * at a time, such a connection kept the real request waiting for up to 20 seconds.
     */
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(0, 8, 10, TimeUnit.SECONDS,
            new SynchronousQueue<>(), r -> {
        Thread t = new Thread(r, "tvhome-upload-conn");
        t.setDaemon(true);
        return t;
    });

    PhoneUploadServer(Context context, File library, Listener listener) {
        this.context = context.getApplicationContext();
        this.library = library;
        this.listener = listener;
        byte[] raw = new byte[5];
        new SecureRandom().nextBytes(raw);
        StringBuilder sb = new StringBuilder();
        for (byte b : raw) sb.append(Integer.toString((b & 0xFF) % 36, 36));
        this.token = sb.toString();
    }

    /** Starts listening; false when no port could be opened. */
    boolean start() {
        for (int port : PORTS) {
            try {
                server = new ServerSocket(port);
                break;
            } catch (IOException e) {
                server = null;
            }
        }
        if (server == null) return false;
        running = true;
        Thread t = new Thread(this::serve, "tvhome-upload");
        t.setDaemon(true);
        t.start();
        return true;
    }

    void stop() {
        running = false;
        workers.shutdownNow();
        try {
            if (server != null) server.close();
        } catch (IOException e) {
            // already closed
        }
    }

    /** The address a phone should open, or null when the TV has no local network address. */
    String url() {
        String ip = localAddress();
        if (ip == null || server == null) return null;
        return "http://" + ip + ":" + server.getLocalPort() + "/" + token;
    }

    /**
     * The TV's Wi-Fi or Ethernet address on the local network. Virtual and tunnel interfaces (VPN, Wi-Fi Direct,
     * mobile data) are skipped when a real one exists, since a phone on the Wi-Fi could not reach them.
     */
    static String localAddress() {
        String best = null;
        int bestRank = Integer.MAX_VALUE;
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) continue;
                String name = ni.getName().toLowerCase(java.util.Locale.ROOT);
                int rank = name.startsWith("wlan") ? 0 : name.startsWith("eth") ? 1
                        : name.contains("tun") || name.contains("ppp") || name.contains("p2p")
                        || name.contains("rmnet") || name.contains("dummy") ? 3 : 2;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress() && rank < bestRank) {
                        best = a.getHostAddress();
                        bestRank = rank;
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            // no network
        }
        return best;
    }

    private void serve() {
        while (running) {
            try {
                Socket s = server.accept();
                s.setSoTimeout(20000);
                try {
                    workers.execute(() -> {
                        try {
                            handle(s);
                        } catch (IOException | RuntimeException e) {
                            // a bad request must not stop the server
                        }
                    });
                } catch (RuntimeException busy) {
                    s.close();   // too many connections at once
                }
            } catch (IOException e) {
                if (!running) return;
            }
        }
    }

    private void handle(Socket s) throws IOException {
        try (Socket socket = s;
             InputStream in = new BufferedInputStream(socket.getInputStream());
             OutputStream out = socket.getOutputStream()) {
            String requestLine = readLine(in);
            if (requestLine == null) return;
            String[] parts = requestLine.split(" ");
            if (parts.length < 2) return;
            String method = parts[0], path = parts[1];
            long length = -1;
            for (String h; (h = readLine(in)) != null && !h.isEmpty(); ) {
                int c = h.indexOf(':');
                if (c > 0 && h.substring(0, c).trim().equalsIgnoreCase("content-length")) {
                    try {
                        length = Long.parseLong(h.substring(c + 1).trim());
                    } catch (NumberFormatException e) {
                        length = -1;
                    }
                }
            }
            if (path.equals("/" + token) && method.equals("GET")) {
                respond(out, 200, "text/html; charset=utf-8", page());
            } else if (path.equals("/" + token + "/up") && method.equals("POST")) {
                if (length <= 0 || length > LIBRARY_BYTES) {
                    drain(in, length);
                    respond(out, 413, "text/plain; charset=utf-8", "Too large");
                } else if (WallpaperRotation.images(library).size() >= LIBRARY_MAX) {
                    drain(in, length);
                    respond(out, 507, "text/plain; charset=utf-8", "Full");
                } else if (receive(in, length)) {
                    respond(out, 200, "text/plain; charset=utf-8", "OK");
                    listener.onUploaded();
                } else {
                    respond(out, 400, "text/plain; charset=utf-8", "Not a picture");
                }
            } else {
                if (method.equals("POST")) drain(in, length);
                respond(out, 404, "text/plain; charset=utf-8", "Not found");
            }
        }
    }

    /** Reads and drops a request body (at most {@link #DRAIN_MAX}) so closing the connection does not reset it. */
    private static void drain(InputStream in, long length) {
        if (length <= 0 || length > DRAIN_MAX) return;
        try {
            byte[] buf = new byte[16384];
            long left = length;
            while (left > 0) {
                int n = in.read(buf, 0, (int) Math.min(buf.length, left));
                if (n < 0) return;
                left -= n;
            }
        } catch (IOException e) {
            // the phone gave up
        }
    }

    /** A new file name that sorts in upload order, even for pictures that arrive in the same millisecond. */
    private File nextFile() {
        return new File(library, String.format(java.util.Locale.ROOT, "w%013d%03d.jpg",
                System.currentTimeMillis(), counter.getAndIncrement() % 1000));
    }

    private boolean receive(InputStream in, long length) throws IOException {
        File target = nextFile();
        File part = new File(target.getPath() + ".upload");
        File dir = part.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) return false;
        long left = length;
        try (FileOutputStream f = new FileOutputStream(part)) {
            byte[] buf = new byte[16384];
            while (left > 0) {
                int n = in.read(buf, 0, (int) Math.min(buf.length, left));
                if (n < 0) {
                    part.delete();
                    return false;
                }
                f.write(buf, 0, n);
                left -= n;
            }
        } catch (IOException e) {
            part.delete();
            throw e;
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(part.getPath(), o);
        if (o.outWidth <= 0 || o.outHeight <= 0 || !part.renameTo(target)) {
            part.delete();
            return false;
        }
        return true;
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) >= 0) {
            if (c == '\n') break;
            if (c != '\r') b.write(c);
            if (b.size() > 8192) throw new IOException("header too long");
        }
        if (c < 0 && b.size() == 0) return null;
        return b.toString("UTF-8");
    }

    private static void respond(OutputStream out, int code, String type, String body) throws IOException {
        byte[] data = body.getBytes(StandardCharsets.UTF_8);
        String head = "HTTP/1.1 " + code + (code == 200 ? " OK" : " Error") + "\r\nContent-Type: " + type
                + "\r\nContent-Length: " + data.length + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.UTF_8));
        out.write(data);
        out.flush();
    }

    /** The page the phone sees (res/raw/upload_page.html): steps in the phone's language, then a photo picker. */
    private String page() {
        try (InputStream in = context.getResources().openRawResource(R.raw.upload_page)) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            return b.toString("UTF-8").replace("__TOKEN__", token);
        } catch (IOException e) {
            return "GRAPE2TV";
        }
    }
}
