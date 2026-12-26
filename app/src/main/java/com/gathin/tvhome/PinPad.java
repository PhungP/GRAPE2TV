package com.gathin.tvhome;

import android.content.Context;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A four-digit keypad that works with the D-pad and with a remote's number keys. */
final class PinPad extends LinearLayout {
    interface Listener {
        void onPin(String pin);
    }

    static final int LENGTH = 4;

    private final StringBuilder digits = new StringBuilder();
    private final TextView dots;
    private Listener listener;
    private Button first;

    PinPad(Context ctx) {
        super(ctx);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        dots = new TextView(ctx);
        dots.setTextColor(0xFFFFFFFF);
        dots.setTextSize(28);
        dots.setGravity(Gravity.CENTER);
        addView(dots, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        String[][] keys = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"", "0", "⌫"}};
        float d = ctx.getResources().getDisplayMetrics().density;
        for (String[] line : keys) {
            LinearLayout row = new LinearLayout(ctx);
            for (String key : line) {
                Button b = new Button(ctx);
                b.setText(key);
                b.setTextSize(18);
                b.setTextColor(0xFFFFFFFF);
                b.setBackgroundResource(R.drawable.settings_choice_bg);
                b.setStateListAnimator(null);
                if (key.isEmpty()) b.setVisibility(INVISIBLE);
                else b.setOnClickListener(v -> press(((Button) v).getText().toString()));
                if (first == null) first = b;
                LayoutParams lp = new LayoutParams((int) (72 * d), (int) (44 * d));
                lp.setMargins((int) (4 * d), (int) (3 * d), (int) (4 * d), (int) (3 * d));
                row.addView(b, lp);
            }
            addView(row, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        }
        show();
    }

    void setListener(Listener l) {
        listener = l;
    }

    void focusFirst() {
        // After the first layout: asked for in onCreate, the focus stays on the scroll view instead.
        post(() -> first.requestFocus());
    }

    /** True when the key was a digit or delete from the remote or a keyboard. */
    boolean onKey(KeyEvent event) {
        int code = event.getKeyCode();
        boolean digit = code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9;
        if (!digit && code != KeyEvent.KEYCODE_DEL) return false;
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            press(digit ? String.valueOf(code - KeyEvent.KEYCODE_0) : "⌫");
        }
        return true;
    }

    private void press(String key) {
        if ("⌫".equals(key)) {
            if (digits.length() > 0) digits.deleteCharAt(digits.length() - 1);
            show();
            return;
        }
        if (digits.length() >= LENGTH) return;
        digits.append(key);
        show();
        if (digits.length() == LENGTH) {
            String pin = digits.toString();
            digits.setLength(0);
            postDelayed(() -> {
                show();
                if (listener != null) listener.onPin(pin);
            }, 150);
        }
    }

    private void show() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < LENGTH; i++) b.append(i < digits.length() ? "●  " : "○  ");
        dots.setText(b.toString().trim());
    }
}
