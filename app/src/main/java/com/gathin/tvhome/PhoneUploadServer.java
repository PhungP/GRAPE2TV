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

    /** The single picture to replace, or null in library mode. */
    private final File dest;
    /** Library mode: every picture is added to this folder (up to {@link #LIBRARY_MAX} of them). */
    private final File library;
    static final int LIBRARY_MAX = 100;
    private static final long LIBRARY_BYTES = 10L * 1024 * 1024;   // what WallpaperRotation.images accepts
    private final Listener listener;
    private final String token;
    private ServerSocket server;
    private volatile boolean running;

    PhoneUploadServer(File dest, Listener listener) {
        this(dest, null, listener);
    }

    /** Library mode: the phone may send several pictures, each saved as a new file in {@code library}. */
    static PhoneUploadServer forLibrary(File library, Listener listener) {
        return new PhoneUploadServer(null, library, listener);
    }

    private PhoneUploadServer(File dest, File library, Listener listener) {
        this.dest = dest;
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
                if (length <= 0 || length > (library != null ? LIBRARY_BYTES : MAX_BYTES)) {
                    respond(out, 413, "text/plain; charset=utf-8", "Too large");
                } else if (library != null && WallpaperRotation.images(library).size() >= LIBRARY_MAX) {
                    respond(out, 507, "text/plain; charset=utf-8", "Full");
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
        File target = dest != null ? dest : new File(library, "w" + System.currentTimeMillis() + ".jpg");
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

    /** The page the phone sees: one button to pick a photo, which is sent as it is. */
    private String page() {
        if (library != null) return libraryPage();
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

    /**
     * Library page: several photos at once. Each is shrunk in the phone's browser to at most 3840 pixels on its long
     * side (a 4K TV needs no more), so a big photo is a few hundred KB over Wi-Fi and stays under the TV's size
     * limit; if the browser cannot do that, the original is sent. Photos go one after another.
     */
    private String libraryPage() {
        return "<!doctype html><html><head><meta charset=utf-8>"
                + "<meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<title>GRAPE2TV</title><style>"
                + "body{margin:0;font-family:sans-serif;background:#111;color:#fff;text-align:center;padding:36px 20px}"
                + "h1{font-size:22px;margin:0 0 6px}p{color:#aab;margin:6px 0 26px}"
                + "label{display:inline-block;background:#2D9CDB;color:#fff;font-size:18px;padding:16px 28px;border-radius:14px}"
                + "input{display:none}#s{margin-top:24px;font-size:16px;line-height:1.6}"
                + "</style></head><body><h1>GRAPE2TV</h1><p>Thêm ảnh vào thư viện hình nền · Add photos to the wallpaper library</p>"
                + "<label>📷 Chọn nhiều ảnh / Choose photos<input id=f type=file accept='image/*' multiple></label>"
                + "<div id=s></div>"
                + "<script>var f=document.getElementById('f'),s=document.getElementById('s');"
                + "function shrink(x){return new Promise(function(ok){try{var u=URL.createObjectURL(x),i=new Image();"
                + "i.onload=function(){var m=3840,k=Math.min(1,m/Math.max(i.width,i.height)),c=document.createElement('canvas');"
                + "c.width=Math.round(i.width*k);c.height=Math.round(i.height*k);c.getContext('2d').drawImage(i,0,0,c.width,c.height);"
                + "c.toBlob(function(b){URL.revokeObjectURL(u);ok(b||x)},'image/jpeg',0.88)};"
                + "i.onerror=function(){ok(x)};i.src=u}catch(e){ok(x)}})}"
                + "f.onchange=async function(){var a=Array.prototype.slice.call(f.files),n=0,bad=0;"
                + "for(var j=0;j<a.length;j++){s.textContent='Đang gửi / Sending '+(j+1)+'/'+a.length+'…';"
                + "try{var b=await shrink(a[j]);var r=await fetch('/" + token + "/up',{method:'POST',body:b});"
                + "if(r.ok)n++;else bad++;if(r.status==507){s.textContent='✗ Thư viện đầy / Library full';return}}catch(e){bad++}}"
                + "s.textContent='✓ '+n+' ảnh đã gửi / sent'+(bad?(' · ✗ '+bad+' lỗi / failed'):'');f.value=''};"
                + "</script></body></html>";
    }
}
