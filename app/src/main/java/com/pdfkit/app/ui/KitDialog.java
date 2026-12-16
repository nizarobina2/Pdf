package com.pdfkit.app.ui;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.pdfkit.app.R;

public final class KitDialog {

    private KitDialog() {
    }

    private static int color(Context c, int attr, int fallback) {
        TypedValue tv = new TypedValue();
        if (c.getTheme().resolveAttribute(attr, tv, true)) {
            if (tv.type >= TypedValue.TYPE_FIRST_COLOR_INT
                    && tv.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                return tv.data;
            }
            try {
                return c.getColor(tv.resourceId);
            } catch (Exception e) {
                return fallback;
            }
        }
        return fallback;
    }

    private static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density);
    }

    public static class Builder {

        private final Context c;
        private String title;
        private String message;
        private View customView;
        private String[] items;
        private DialogInterface.OnClickListener itemClick;
        private CharSequence positiveText;
        private DialogInterface.OnClickListener positiveClick;
        private CharSequence negativeText;
        private DialogInterface.OnClickListener negativeClick;
        private boolean cancelable = true;
        private boolean bottom;

        public Builder(Context c) {
            this.c = c;
        }

        public Builder setTitle(int res) {
            this.title = c.getString(res);
            return this;
        }

        public Builder setTitle(CharSequence t) {
            this.title = t == null ? "" : t.toString();
            return this;
        }

        public Builder setMessage(int res) {
            this.message = c.getString(res);
            return this;
        }

        public Builder setMessage(CharSequence m) {
            this.message = m == null ? "" : m.toString();
            return this;
        }

        public Builder setView(View v) {
            this.customView = v;
            return this;
        }

        public Builder setItems(CharSequence[] list, DialogInterface.OnClickListener l) {
            String[] out = new String[list.length];
            for (int i = 0; i < list.length; i++) out[i] = list[i].toString();
            this.items = out;
            this.itemClick = l;
            return this;
        }

        public Builder setPositiveButton(int res, DialogInterface.OnClickListener l) {
            this.positiveText = c.getString(res);
            this.positiveClick = l;
            return this;
        }

        public Builder setPositiveButton(CharSequence t, DialogInterface.OnClickListener l) {
            this.positiveText = t;
            this.positiveClick = l;
            return this;
        }

        public Builder setNegativeButton(int res, DialogInterface.OnClickListener l) {
            this.negativeText = c.getString(res);
            this.negativeClick = l;
            return this;
        }

        public Builder setCancelable(boolean b) {
            this.cancelable = b;
            return this;
        }

        public Builder bottom() {
            this.bottom = true;
            return this;
        }

        public AlertDialog show() {
            AlertDialog d = create();
            d.show();
            return d;
        }

        public AlertDialog create() {
            int surface = color(c, com.google.android.material.R.attr.colorSurface, Color.WHITE);
            int onSurface = color(c, com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
            int variant = color(c, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY);
            int primary = color(c, com.google.android.material.R.attr.colorPrimary, 0xFFD1453B);

            LinearLayout box = new LinearLayout(c);
            box.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(c, bottom ? 22 : 18));
            bg.setColor(surface);
            box.setBackground(bg);
            int pad = dp(c, 20);
            int bottomPad = dp(c, bottom ? 22 : 12);
            box.setPadding(pad, pad, pad, bottomPad);

            if (title != null && !title.isEmpty()) {
                TextView t = new TextView(c);
                t.setText(title);
                t.setTextSize(17);
                t.setTypeface(Typeface.DEFAULT_BOLD);
                t.setTextColor(onSurface);
                box.addView(t, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
            }

            if (message != null && !message.isEmpty()) {
                TextView m = new TextView(c);
                m.setText(message);
                m.setTextSize(14);
                m.setTextColor(variant);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = dp(c, 10);
                box.addView(m, lp);
            }

            if (customView != null) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = dp(c, 12);
                box.addView(customView, lp);
            }

            if (items != null && items.length > 0) {
                ScrollView sc = new ScrollView(c);
                sc.setVerticalScrollBarEnabled(false);
                LinearLayout list = new LinearLayout(c);
                list.setOrientation(LinearLayout.VERTICAL);
                for (int i = 0; i < items.length; i++) {
                    final int idx = i;
                    TextView row = new TextView(c);
                    row.setText(items[i]);
                    row.setTextSize(15);
                    row.setTextColor(onSurface);
                    row.setPadding(0, dp(c, 13), 0, dp(c, 13));
                    row.setOnClickListener(v -> {
                        if (itemClick != null) itemClick.onClick(null, idx);
                        ref[0].dismiss();
                    });
                    list.addView(row, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT));
                    if (i < items.length - 1) {
                        View line = new View(c);
                        line.setBackgroundColor(color(c, com.google.android.material.R.attr.colorOutline, 0x1E000000));
                        list.addView(line, new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, 1));
                    }
                }
                sc.addView(list);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = dp(c, 8);
                box.addView(sc, lp);
            }

            if (positiveText != null || negativeText != null) {
                LinearLayout row = new LinearLayout(c);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.END);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = dp(c, 14);
                if (negativeText != null) {
                    TextView b = textButton(negativeText.toString(), variant, v -> {
                        if (negativeClick != null) negativeClick.onClick(null, DialogInterface.BUTTON_NEGATIVE);
                        ref[0].dismiss();
                    });
                    row.addView(b);
                }
                if (positiveText != null) {
                    TextView b = textButton(positiveText.toString(), primary, v -> {
                        if (positiveClick != null) positiveClick.onClick(null, DialogInterface.BUTTON_POSITIVE);
                        ref[0].dismiss();
                    });
                    row.addView(b);
                }
                box.addView(row, lp);
            }

            final AlertDialog[] ref = new AlertDialog[1];
            AlertDialog d = new AlertDialog.Builder(c).create();
            ref[0] = d;
            this.ref = ref;
            d.setView(box);
            d.setCancelable(cancelable);
            d.setCanceledOnTouchOutside(cancelable);
            d.setOnDismissListener(dialog -> this.ref = null);
            Window w = d.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                w.setWindowAnimations(bottom ? R.style.Anim_PdfKit_Sheet : R.style.Anim_PdfKit_Dialog);
                w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                w.setGravity(bottom ? Gravity.BOTTOM : Gravity.CENTER);
            }
            return d;
        }

        private AlertDialog[] ref;

        private TextView textButton(String label, int tint, View.OnClickListener l) {
            TextView b = new TextView(c);
            b.setText(label);
            b.setTextSize(14);
            b.setTypeface(Typeface.DEFAULT_BOLD);
            b.setTextColor(tint);
            b.setPadding(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 10));
            b.setBackgroundResource(R.drawable.bg_btn_outline);
            b.setBackground(null);
            b.setOnClickListener(l);
            return b;
        }
    }
}
