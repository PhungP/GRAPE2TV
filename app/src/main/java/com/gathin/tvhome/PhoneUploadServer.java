package com.gathin.tvhome;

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
import java.util.Collections;

/**
 * A tiny web server that lives only while the "Upload from phone" dialog is open. The dialog shows its address as
 * a QR code; a phone on the same Wi-Fi opens it, picks a photo and sends it here. The address carries a random
 * code, so nothing else on the network can push a picture, and the server accepts one picture at a time of at
 * most {@link #MAX_BYTES} bytes, which must decode as an image before it replaces the wallpaper.
 */
final class PhoneUploadServer {
    static final long MAX_BYTES = 40L * 1024 * 1024;
    private static final int[] PORTS = {8686, 8687, 8688, 8689, 0};

    interface Listener {
        /** From a server thread: a picture was saved to the destination file. */
        void onUploaded();
    }

    private final File dest;
    private final Listener listener;
    private final String token;
    private ServerSocket server;
    private volatile boolean running;

    PhoneUploadServer(File dest, Listener listener) {
        this.dest = dest;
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

    static String localAddress() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a.getHostAddress();
                }
            }
        } catch (IOException | RuntimeException e) {
            // no network
        }
        return null;
    }

    private void serve() {
        while (running) {
            try {
                Socket s = server.accept();
                s.setSoTimeout(20000);
                handle(s);
            } catch (IOException e) {
                if (!running) return;
            } catch (RuntimeException e) {
                // a bad request must not stop the server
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
                if (length <= 0 || length > MAX_BYTES) {
                    respond(out, 413, "text/plain; charset=utf-8", "Too large");
                } else if (receive(in, length)) {
                    respond(out, 200, "text/plain; charset=utf-8", "OK");
                    listener.onUploaded();
                } else {
                    respond(out, 400, "text/plain; charset=utf-8", "Not a picture");
                }
            } else {
                respond(out, 404, "text/plain; charset=utf-8", "Not found");
            }
        }
    }

    private boolean receive(InputStream in, long length) throws IOException {
        File part = new File(dest.getPath() + ".upload");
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
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(part.getPath(), o);
        if (o.outWidth <= 0 || o.outHeight <= 0 || !part.renameTo(dest)) {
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

    /** The page the phone sees: one button to pick a photo, which is sent as it is. */
    private String page() {
        return "<!doctype html><html><head><meta charset=utf-8>"
                + "<meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<title>GRAPE2TV</title><style>"
                + "body{margin:0;font-family:sans-serif;background:#111;color:#fff;text-align:center;padding:36px 20px}"
                + "h1{font-size:22px;margin:0 0 6px}p{color:#aab;margin:6px 0 26px}"
                + "label{display:inline-block;background:#2D9CDB;color:#fff;font-size:18px;padding:16px 28px;border-radius:14px}"
                + "input{display:none}#s{margin-top:24px;font-size:16px}img{max-width:100%;margin-top:18px;border-radius:12px}"
                + "</style></head><body><h1>GRAPE2TV</h1><p>Chọn ảnh nền cho TV · Pick a wallpaper for your TV</p>"
                + "<label>📷 Chọn ảnh / Choose photo<input id=f type=file accept='image/*'></label>"
                + "<div id=s></div><img id=p>"
                + "<script>var f=document.getElementById('f'),s=document.getElementById('s'),p=document.getElementById('p');"
                + "f.onchange=function(){var x=f.files[0];if(!x)return;p.src=URL.createObjectURL(x);"
                + "s.textContent='Đang gửi… / Sending…';"
                + "fetch('/" + token + "/up',{method:'POST',body:x}).then(function(r){"
                + "s.textContent=r.ok?'✓ Đã gửi lên TV / Sent to the TV':'✗ Lỗi / Failed ('+r.status+')'})"
                + ".catch(function(){s.textContent='✗ Lỗi / Failed'})};</script></body></html>";
    }
}
