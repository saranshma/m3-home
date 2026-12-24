package com.gathin.tvhome.m3;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.gathin.tvhome.InputNamesBridge;
import com.gathin.tvhome.R;

import java.util.function.Consumer;

/**
 * What the remote's Settings button opens when quick settings (M3Panel) is switched off: the gear's drop-down, with System
 * settings and Launcher settings, at the top right over whatever is on screen. Translucent and in a task of its own,
 * so the app behind keeps running and Back returns to it. Pressing Settings again closes it. The gear on Home shows
 * the same list (list()) as a pop-up of its own.
 */
public final class M3SettingsMenu extends Activity {

    static final int WIDTH = 220;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        M3Style.init(this);
        FrameLayout root = new FrameLayout(this);
        root.setClipChildren(false);
        root.setOnClickListener(v -> finish());
        LinearLayout list = list(this, i -> {
            try {
                startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (ActivityNotFoundException | SecurityException e) {
                Toast.makeText(this, "Couldn't open that", Toast.LENGTH_SHORT).show();
            }
            finish();
        });
        list.setElevation(M3Style.u(12));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(M3Style.u(WIDTH),
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
        lp.topMargin = M3Style.u(64);                 // under the gear, where Home's own drop-down opens
        lp.rightMargin = M3Style.u(44);
        root.addView(list, lp);
        setContentView(root);
        list.getChildAt(1).requestFocus();
    }

    /** Settings pressed again while the menu is up. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        finish();
    }

    /** Anything else taking the screen (Home, an app, a screensaver) closes the menu. */
    @Override
    @SuppressWarnings("deprecation")
    protected void onPause() {
        super.onPause();
        finish();
        overridePendingTransition(0, 0);
    }

    /** The menu itself; its first row is child 1, after the heading. */
    static LinearLayout list(Activity a, Consumer<Intent> open) {
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(M3Style.u(8), M3Style.u(10), M3Style.u(8), M3Style.u(8));
        list.setClipToPadding(false);                 // a focused row grows into the padding: keep its round ends
        list.setBackground(M3Style.round(M3Style.surfaceHigh, 22));
        TextView head = text(a, 10, M3Style.flex(650, 100));
        head.setText("Settings");
        head.setTextColor(M3Style.onSurfaceVar);
        head.setPadding(M3Style.u(12), 0, 0, M3Style.u(8));
        list.addView(head);
        addRow(a, list, R.drawable.m3_ic_settings, "System settings", null,
                () -> open.accept(InputNamesBridge.systemSettings(a)));
        addRow(a, list, R.drawable.m3_ic_tune, "Launcher settings", M3Update.available(a) != null ? "Update available" : null,
                () -> open.accept(new Intent(a, M3Settings.class)));
        return list;
    }

    static void addRow(Activity a, LinearLayout list, int icon, String label, String note, Runnable action) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(M3Style.u(12), 0, M3Style.u(14), 0);
        row.setFocusable(true);
        ImageView ic = new ImageView(a);
        ic.setImageResource(icon);
        row.addView(ic, new LinearLayout.LayoutParams(M3Style.u(14), M3Style.u(14)));
        TextView name = text(a, 12, M3Style.flex(680, 100));
        name.setText(label);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1);
        np.leftMargin = M3Style.u(10);
        row.addView(name, np);
        TextView st = text(a, 9, M3Style.flex(520, 100));
        if (note != null) st.setText(note);
        row.addView(st);
        Runnable paint = () -> {
            boolean f = row.isFocused();
            row.setBackground(f ? M3Style.round(M3Style.primary, 99) : null);
            int fg = f ? M3Style.onPrimary : M3Style.onSurface;
            name.setTextColor(fg);
            ic.setImageTintList(ColorStateList.valueOf(fg));
            st.setTextColor(f ? M3Style.onPrimary : M3Style.onSurfaceVar);
        };
        row.setOnFocusChangeListener((v, has) -> { paint.run(); M3Style.springScale(v, has ? 1.04f : 1f); });
        row.setOnClickListener(v -> action.run());
        paint.run();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, M3Style.u(34));
        lp.topMargin = M3Style.u(2);
        list.addView(row, lp);
    }

    private static TextView text(Activity a, float size, Typeface tf) {
        TextView t = new TextView(a);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, M3Style.u(size));
        t.setTypeface(tf);
        t.setTextColor(M3Style.onSurface);
        t.setIncludeFontPadding(false);
        return t;
    }
}
