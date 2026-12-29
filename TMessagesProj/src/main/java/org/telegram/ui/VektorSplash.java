package org.telegram.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;

/** "V" grows into "Vektor" once per app start. */
class VektorSplash {

    private static boolean shown;

    static void show(Context context, FrameLayout parent) {
        if (shown) {
            return;
        }
        shown = true;
        FrameLayout splash = new FrameLayout(context);
        splash.setBackgroundColor(VektorFragment.BG);
        splash.setClickable(true);
        TextView text = VektorFragment.label(context, "V", 72, VektorFragment.accent());
        text.setTypeface(AndroidUtilities.bold());
        text.setScaleX(0.4f);
        text.setScaleY(0.4f);
        splash.addView(text, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        parent.addView(splash, new FrameLayout.LayoutParams(-1, -1));
        splash.setElevation(AndroidUtilities.dp(32));
        text.animate().scaleX(1f).scaleY(1f).setDuration(450).start();
        if (VektorData.isPremium() && VektorData.myEmoji() >= 0) {
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(VektorEmoji.widthFor(VektorData.myEmoji(), AndroidUtilities.dp(110)), AndroidUtilities.dp(110), Gravity.CENTER);
            lp.bottomMargin = AndroidUtilities.dp(170);
            splash.addView(new VektorEmoji(context, VektorData.myEmoji()), lp);
        }
        AndroidUtilities.runOnUIThread(() -> text.setText("Vektor"), 500);
        AndroidUtilities.runOnUIThread(() -> splash.animate().alpha(0f).setDuration(300).withEndAction(() -> parent.removeView(splash)).start(), 1300);
    }
}
