package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;

/** Shared look of the Vektor screens. */
public abstract class VektorFragment extends BaseFragment implements MainTabsActivity.TabFragmentDelegate {

    public static final int BG = 0xFF141018;
    public static final int CARD = 0xFF1E1826;
    public static final int TEXT = 0xFFFFFFFF;
    public static final int HINT = 0xFF9C93AB;

    protected boolean inTabs;

    public static int accent() {
        return VektorData.prefs().getInt("accent", 0xFFA855F7);
    }

    @Override
    public ActionBar createActionBar(Context context) {
        return null;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public boolean isLightStatusBar() {
        return false;
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        if (fragmentView != null) {
            int tabs = inTabs ? dp(DialogsActivity.MAIN_TABS_HEIGHT_WITH_MARGINS) : 0;
            fragmentView.setPadding(left, top, right, bottom + tabs);
        }
    }

    /** Padding before the first inset pass. */
    protected void initPadding(View view) {
        view.setBackgroundColor(BG);
        view.setPadding(0, AndroidUtilities.statusBarHeight, 0,
                AndroidUtilities.navigationBarHeight + (inTabs ? dp(DialogsActivity.MAIN_TABS_HEIGHT_WITH_MARGINS) : 0));
    }

    /** A scrolling page with a title; returns the column that takes the content. */
    protected LinearLayout page(Context context, String title) {
        ScrollView scroll = new ScrollView(context);
        scroll.setClipToPadding(true);
        initPadding(scroll);
        LinearLayout column = column(context);
        column.setPadding(dp(14), dp(8), dp(14), dp(24));
        scroll.addView(column, new FrameLayout.LayoutParams(-1, -2));
        TextView t = label(context, title, 24, TEXT);
        t.setTypeface(AndroidUtilities.bold());
        t.setPadding(0, dp(8), 0, dp(12));
        column.addView(t);
        fragmentView = scroll;
        return column;
    }

    public static LinearLayout column(Context context) {
        LinearLayout l = new LinearLayout(context);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static TextView label(Context context, CharSequence text, int size, int color) {
        TextView t = new TextView(context);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    public static GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    public static TextView button(Context context, String text, boolean filled, View.OnClickListener click) {
        TextView t = label(context, text, 15, TEXT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), dp(11), dp(14), dp(11));
        t.setBackground(round(filled ? accent() : CARD, 12));
        t.setOnClickListener(click);
        return t;
    }

    public static TextView row(Context context, LinearLayout parent, String text, View.OnClickListener click) {
        TextView t = button(context, text, false, click);
        t.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        parent.addView(t, lp);
        return t;
    }

    public static EditText input(Context context, String hint) {
        EditText e = new EditText(context);
        e.setHint(hint);
        e.setTextColor(TEXT);
        e.setHintTextColor(HINT);
        e.setTextSize(15);
        e.setPadding(dp(14), dp(11), dp(14), dp(11));
        e.setBackground(round(CARD, 12));
        return e;
    }

    public void toast(String text) {
        Context c = getParentActivity();
        if (c != null && !TextUtils.isEmpty(text)) {
            Toast.makeText(c, text, Toast.LENGTH_LONG).show();
        }
    }

    public interface Choice {
        void pick(int index);
    }

    public void choose(String title, CharSequence[] items, Choice choice) {
        if (getParentActivity() != null) {
            showDialog(new AlertDialog.Builder(getParentActivity(), AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                    .setTitle(title)
                    .setItems(items, (d, i) -> choice.pick(i))
                    .create());
        }
    }

    public interface Text {
        void set(String value);
    }

    public void ask(String title, Text done) {
        if (getParentActivity() == null) {
            return;
        }
        EditText e = new EditText(getParentActivity());
        e.setTextColor(TEXT);
        showDialog(new AlertDialog.Builder(getParentActivity(), AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle(title)
                .setView(e)
                .setPositiveButton("OK", (d, w) -> done.set(e.getText().toString().trim()))
                .setNegativeButton("Bekor", null)
                .create());
    }
}
