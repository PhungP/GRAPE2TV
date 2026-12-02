package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** The two dialogs that show a QR code: "Upload from phone" and "About". */
final class QrDialogs {
    static final String REPO_URL = "https://github.com/PhungP/GRAPE2TV";

    private QrDialogs() {
    }

    private static ImageView qrView(Context c, String text, int sizeDp) {
        float d = c.getResources().getDisplayMetrics().density;
        QrCode qr = QrCode.encode(text);
        if (qr == null) return null;
        int scale = Math.max(2, Math.round(sizeDp * d) / (qr.size + 8));
        Bitmap b = qr.toBitmap(scale, Color.BLACK, Color.WHITE);
        ImageView v = new ImageView(c);
        v.setImageBitmap(b);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setLayoutParams(new LinearLayout.LayoutParams(Math.round(sizeDp * d), Math.round(sizeDp * d)));
        return v;
    }

    private static TextView line(Context c, CharSequence text, int sp, int color) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Math.round(6 * c.getResources().getDisplayMetrics().density), 0, 0);
        return t;
    }

    /** Starts the upload server and shows its address as a QR code until the dialog is closed or a picture arrives. */
    static void phoneUpload(Activity activity, Runnable onUploaded) {
        float d = activity.getResources().getDisplayMetrics().density;
        // The listener needs the dialog, so it is wired through a holder.
        final AlertDialog[] holder = new AlertDialog[1];
        PhoneUploadServer srv = new PhoneUploadServer(OnlineWallpaper.file(activity), () -> activity.runOnUiThread(() -> {
            if (activity.isDestroyed()) return;
            OnlineWallpaper.useCustom(activity);
            if (holder[0] != null) holder[0].dismiss();
            Toast.makeText(activity, R.string.upload_done, Toast.LENGTH_LONG).show();
            onUploaded.run();
        }));
        if (!srv.start()) {
            Toast.makeText(activity, R.string.upload_no_server, Toast.LENGTH_LONG).show();
            return;
        }
        String url = srv.url();
        if (url == null) {
            srv.stop();
            Toast.makeText(activity, R.string.upload_no_network, Toast.LENGTH_LONG).show();
            return;
        }
        // QR on the left, instructions on the right: fits a wide, short TV screen.
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Math.round(20 * d);
        box.setPadding(pad, pad / 2, pad, 0);
        ImageView qr = qrView(activity, url, 190);
        if (qr != null) box.addView(qr);
        LinearLayout text = new LinearLayout(activity);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setPadding(pad, 0, 0, 0);
        TextView steps = line(activity, activity.getString(R.string.upload_steps), 14, 0xFFDDE3E8);
        steps.setGravity(Gravity.START);
        TextView address = line(activity, url.replace("http://", ""), 14, 0xFF74C7FF);
        address.setGravity(Gravity.START);
        text.addView(steps);
        text.addView(address);
        box.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        holder[0] = new AlertDialog.Builder(activity)
                .setTitle(R.string.upload_title)
                .setView(box)
                .setNegativeButton(android.R.string.cancel, null)
                .setOnDismissListener(x -> srv.stop())
                .create();
        holder[0].show();
    }

    /**
     * Starts the library upload server (several photos, each added to the wallpaper library) and shows its address as
     * a QR code. The dialog stays open while pictures arrive, counting them; {@code onDone} runs when it is closed
     * after at least one picture came.
     */
    static void libraryUpload(Activity activity, Runnable onDone) {
        float d = activity.getResources().getDisplayMetrics().density;
        final int[] received = {0};
        final TextView[] counter = new TextView[1];
        PhoneUploadServer srv = PhoneUploadServer.forLibrary(WallpaperLibrary.dir(activity), () -> activity.runOnUiThread(() -> {
            if (activity.isDestroyed()) return;
            received[0]++;
            if (counter[0] != null) counter[0].setText(activity.getString(R.string.library_received, received[0]));
        }));
        if (!srv.start()) {
            Toast.makeText(activity, R.string.upload_no_server, Toast.LENGTH_LONG).show();
            return;
        }
        String url = srv.url();
        if (url == null) {
            srv.stop();
            Toast.makeText(activity, R.string.upload_no_network, Toast.LENGTH_LONG).show();
            return;
        }
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Math.round(20 * d);
        box.setPadding(pad, pad / 2, pad, 0);
        ImageView qr = qrView(activity, url, 190);
        if (qr != null) box.addView(qr);
        LinearLayout text = new LinearLayout(activity);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setPadding(pad, 0, 0, 0);
        TextView steps = line(activity, activity.getString(R.string.library_steps), 14, 0xFFDDE3E8);
        steps.setGravity(Gravity.START);
        TextView address = line(activity, url.replace("http://", ""), 14, 0xFF74C7FF);
        address.setGravity(Gravity.START);
        counter[0] = line(activity, activity.getString(R.string.library_received, 0), 15, 0xFFFFFFFF);
        counter[0].setGravity(Gravity.START);
        text.addView(steps);
        text.addView(address);
        text.addView(counter[0]);
        box.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        new AlertDialog.Builder(activity)
                .setTitle(R.string.library_upload_title)
                .setView(box)
                .setPositiveButton(R.string.done, null)
                .setOnDismissListener(x -> {
                    srv.stop();
                    if (received[0] > 0 && !activity.isDestroyed()) onDone.run();
                })
                .show();
    }

    /** App name and version, the project page (with its QR code) and the credits. */
    static void about(Activity activity) {
        float d = activity.getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = Math.round(20 * d);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(line(activity, activity.getString(R.string.app_name) + " " + Updater.currentVersion(activity), 20, Color.WHITE));
        ImageView qr = qrView(activity, REPO_URL, 150);
        if (qr != null) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) qr.getLayoutParams();
            lp.topMargin = Math.round(10 * d);
            box.addView(qr);
        }
        box.addView(line(activity, REPO_URL, 14, 0xFF74C7FF));
        box.addView(line(activity, activity.getString(R.string.about_credits), 15, 0xFFFFFFFF));
        box.addView(line(activity, activity.getString(R.string.about_developer), 15, 0xFFFFFFFF));
        box.addView(line(activity, activity.getString(R.string.about_fork), 12, 0xFFACB8C1));
        box.addView(line(activity, activity.getString(R.string.about_copyright), 12, 0xFFACB8C1));
        new AlertDialog.Builder(activity)
                .setTitle(R.string.about_title)
                .setView(box)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }
}
