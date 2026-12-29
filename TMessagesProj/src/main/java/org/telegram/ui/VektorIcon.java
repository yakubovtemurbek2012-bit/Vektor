package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.widget.TextView;

/** Plain line icons (generated). A text that starts with a symbol gets the matching icon instead. */
class VektorIcon extends Drawable {

    private static final String[][] ICONS = {
            {"\ud83d\udc4d", "M7,11 L7,20 L4,20 L4,11 Z M7,11 L11,4 C13,3 14.5,4.5 14,7 L13,10 L18.5,10 C20,10 21,11.3 20.6,12.7 L18.8,18.7 C18.5,19.5 17.8,20 17,20 L7,20"},
            {"\u2764", "M12,20 C6,16 3,12.5 3,9 C3,4.5 9,3.5 12,8 C15,3.5 21,4.5 21,9 C21,12.5 18,16 12,20 Z"},
            {"\ud83d\udcac", "M4,5 L20,5 L20,16 L11,16 L6,20 L6,16 L4,16 Z M8,9 L16,9 M8,12 L13,12"},
            {"\u2197", "M14,5 L20,11 L14,17 L14,13 C9,13 6,15 4,19 C4,12 8,9 14,9 Z"},
            {"\ud83d\udd16", "M6,4 L18,4 L18,20 L12,16 L6,20 Z"},
            {"\u2795", "M12,5 L12,19 M5,12 L19,12"},
            {"\u22ef", "M6,12 C6,12.6 5.6,13 5,13 C4.4,13 4,12.6 4,12 C4,11.4 4.4,11 5,11 C5.6,11 6,11.4 6,12 ZM13,12 C13,12.6 12.6,13 12,13 C11.4,13 11,12.6 11,12 C11,11.4 11.4,11 12,11 C12.6,11 13,11.4 13,12 ZM20,12 C20,12.6 19.6,13 19,13 C18.4,13 18,12.6 18,12 C18,11.4 18.4,11 19,11 C19.6,11 20,11.4 20,12 Z"},
            {"\ud83d\udd0d", "M16.5,10.5 C16.5,13.8 13.8,16.5 10.5,16.5 C7.2,16.5 4.5,13.8 4.5,10.5 C4.5,7.2 7.2,4.5 10.5,4.5 C13.8,4.5 16.5,7.2 16.5,10.5 Z M15,15 L20,20"},
            {"\u23f3", "M20.5,12 C20.5,16.7 16.7,20.5 12,20.5 C7.3,20.5 3.5,16.7 3.5,12 C3.5,7.3 7.3,3.5 12,3.5 C16.7,3.5 20.5,7.3 20.5,12 Z M12,7 L12,12 L15.5,14"},
            {"\ud83d\udd52", "M20.5,12 C20.5,16.7 16.7,20.5 12,20.5 C7.3,20.5 3.5,16.7 3.5,12 C3.5,7.3 7.3,3.5 12,3.5 C16.7,3.5 20.5,7.3 20.5,12 Z M12,7 L12,12 L15.5,14"},
            {"\u23f1", "M20.5,12 C20.5,16.7 16.7,20.5 12,20.5 C7.3,20.5 3.5,16.7 3.5,12 C3.5,7.3 7.3,3.5 12,3.5 C16.7,3.5 20.5,7.3 20.5,12 Z M12,7 L12,12 L15.5,14"},
            {"\u23f0", "M20.5,12 C20.5,16.7 16.7,20.5 12,20.5 C7.3,20.5 3.5,16.7 3.5,12 C3.5,7.3 7.3,3.5 12,3.5 C16.7,3.5 20.5,7.3 20.5,12 Z M12,7 L12,12 L15.5,14"},
            {"\ud83d\udcc2", "M3,6 L9,6 L11,8 L21,8 L21,18 L3,18 Z"},
            {"\ud83d\udce2", "M4,10 L8,10 L17,5 L17,19 L8,14 L4,14 Z M8,14 L9.5,20 M20,9 L20,15"},
            {"\ud83d\udc8e", "M7,5 L17,5 L21,10 L12,20 L3,10 Z M3,10 L21,10"},
            {"\u2b50", "M12,3 L14.4,8.8 L20.6,9.2 L15.8,13.2 L17.3,19.3 L12,16 L6.7,19.3 L8.2,13.2 L3.4,9.2 L9.6,8.8 Z"},
            {"\ud83d\udcf0", "M4,5 L17,5 L17,19 L4,19 Z M17,9 L20,9 L20,19 L17,19 M7,9 L14,9 M7,12.5 L14,12.5 M7,16 L11,16"},
            {"\ud83c\udfa8", "M12,3 C4,3 1,12 6,18 C9,21.5 13,21 13,18.5 C13,16.5 12,15 15,15 C20,15 22,13 21,10 C20,6 16,3 12,3 ZM8.5,11 C8.5,11.6 8.1,12 7.5,12 C6.9,12 6.5,11.6 6.5,11 C6.5,10.4 6.9,10 7.5,10 C8.1,10 8.5,10.4 8.5,11 ZM12,7.5 C12,8.1 11.6,8.5 11,8.5 C10.4,8.5 10,8.1 10,7.5 C10,6.9 10.4,6.5 11,6.5 C11.6,6.5 12,6.9 12,7.5 ZM16.5,8 C16.5,8.6 16.1,9 15.5,9 C14.9,9 14.5,8.6 14.5,8 C14.5,7.4 14.9,7 15.5,7 C16.1,7 16.5,7.4 16.5,8 Z"},
            {"\ud83d\ude0e", "M21,12 C21,17 17,21 12,21 C7,21 3,17 3,12 C3,7 7,3 12,3 C17,3 21,7 21,12 Z M12,7 L13.4,10.1 L16.8,10.5 L14.2,12.7 L14.9,16 L12,14.3 L9.1,16 L9.8,12.7 L7.2,10.5 L10.6,10.1 Z"},
            {"\ud83d\uddbc", "M4,5 L20,5 L20,19 L4,19 Z M4,16 L9,11 L14,16 L17,13 L20,16M16.8,9 C16.8,9.7 16.2,10.3 15.5,10.3 C14.8,10.3 14.2,9.7 14.2,9 C14.2,8.3 14.8,7.7 15.5,7.7 C16.2,7.7 16.8,8.3 16.8,9 Z"},
            {"\ud83c\udfaf", "M21,12 C21,17 17,21 12,21 C7,21 3,17 3,12 C3,7 7,3 12,3 C17,3 21,7 21,12 ZM17,12 C17,14.8 14.8,17 12,17 C9.2,17 7,14.8 7,12 C7,9.2 9.2,7 12,7 C14.8,7 17,9.2 17,12 ZM13,12 C13,12.6 12.6,13 12,13 C11.4,13 11,12.6 11,12 C11,11.4 11.4,11 12,11 C12.6,11 13,11.4 13,12 Z"},
            {"\ud83d\udcca", "M4,20 L20,20 M7,20 L7,12 M12,20 L12,5 M17,20 L17,9"},
            {"\ud83d\udce5", "M12,4 L12,15 M7,10.5 L12,15.5 L17,10.5 M5,20 L19,20"},
            {"\u2b07", "M12,4 L12,15 M7,10.5 L12,15.5 L17,10.5 M5,20 L19,20"},
            {"\ud83d\udcf6", "M5,19 L5,16 M10,19 L10,13 M15,19 L15,9 M20,19 L20,5"},
            {"\ud83d\udee1", "M12,3 L20,6 C20,13 17,18 12,21 C7,18 4,13 4,6 Z"},
            {"\ud83c\udfa7", "M4,15 C4,1 20,1 20,15 M4,14 L8,14 L8,20 L4,20 Z M16,14 L20,14 L20,20 L16,20 Z"},
            {"\ud83d\udc64", "M16,8 C16,10.2 14.2,12 12,12 C9.8,12 8,10.2 8,8 C8,5.8 9.8,4 12,4 C14.2,4 16,5.8 16,8 Z M4,20 C5,13 19,13 20,20"},
            {"\ud83d\udcd2", "M6,3 L19,3 L19,21 L6,21 Z M3,7 L6,7 M3,12 L6,12 M3,17 L6,17M15,10 C15,11.4 13.9,12.5 12.5,12.5 C11.1,12.5 10,11.4 10,10 C10,8.6 11.1,7.5 12.5,7.5 C13.9,7.5 15,8.6 15,10 Z M9,17 C10,13.5 15,13.5 16,17"},
            {"\u2699", "M12,2.5 L14.9,5.1 L18.7,5.3 L18.9,9.1 L21.5,12 L18.9,14.9 L18.7,18.7 L14.9,18.9 L12,21.5 L9.1,18.9 L5.3,18.7 L5.1,14.9 L2.5,12 L5.1,9.1 L5.3,5.3 L9.1,5.1 ZM15,12 C15,13.7 13.7,15 12,15 C10.3,15 9,13.7 9,12 C9,10.3 10.3,9 12,9 C13.7,9 15,10.3 15,12 Z"},
            {"\ud83d\udccc", "M9,3 L15,3 L14,10 L17,14 L7,14 L10,10 Z M12,14 L12,21"},
            {"\ud83d\ude34", "M19,15 C12,17 7,12 9,5 C4,7 3,13 6,17 C10,22 17,20 19,15 Z"},
            {"\ud83d\udea9", "M5,21 L5,4 L19,4 L16,8.5 L19,13 L5,13"},
            {"\ud83c\udfac", "M4,7 L20,7 L20,19 L4,19 Z M4,11 L20,11 M8,7 L10,11 M13,7 L15,11"},
            {"\u2705", "M4,12.5 L9.5,18 L20,7"},
            {"\ud83d\udd12", "M5,11 L19,11 L19,20 L5,20 Z M8,11 L8,8 C8,3 16,3 16,8 L16,11"},
            {"\u26f6", "M4,9 L4,4 L9,4 M15,4 L20,4 L20,9 M20,15 L20,20 L15,20 M9,20 L4,20 L4,15"},
            {"\u21bb", "M19,8 C15,1 4,4 4,12 C4,21 16,23 20,15 M19,3 L19,8.5 L13.5,8.5"},
            {"\ud83d\udd25", "M12,3 C13,8 19,9 18.5,15 C18,19 15,21 12,21 C9,21 5.5,19 5.5,15 C5.5,12 7,10 9,9 C9,11 10,12 11,12 C10,9 11,5 12,3 Z"},
            {"\u25b6", "M7,4 L20,12 L7,20 Z"},
            {"\ud83d\uddd1", "M4,7 L20,7 M9,7 L9,4 L15,4 L15,7 M6,7 L7,20 L17,20 L18,7"},
            {"\ud83c\udf81", "M4,11 L20,11 L20,20 L4,20 Z M3,7 L21,7 L21,11 L3,11 Z M12,7 L12,20 M12,7 C5,7 6,1 12,7 C18,1 19,7 12,7"},
            {"\ud83c\udf89", "M4,11 L20,11 L20,20 L4,20 Z M3,7 L21,7 L21,11 L3,11 Z M12,7 L12,20 M12,7 C5,7 6,1 12,7 C18,1 19,7 12,7"},
            {"\ud83e\ude99", "M21,12 C21,17 17,21 12,21 C7,21 3,17 3,12 C3,7 7,3 12,3 C17,3 21,7 21,12 Z M8,8.5 L12,16 L16,8.5"},
            {"\ud83d\udc41", "M2,12 C7,4 17,4 22,12 C17,20 7,20 2,12 ZM15,12 C15,13.7 13.7,15 12,15 C10.3,15 9,13.7 9,12 C9,10.3 10.3,9 12,9 C13.7,9 15,10.3 15,12 Z"},
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path;
    private final int size;

    private VektorIcon(String data, int color, int size) {
        path = VektorEmoji.path(data);
        this.size = size;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.8f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
    }

    /** Sets the text, turning a leading symbol into an icon on the left, or above when top is set. */
    static void set(TextView view, CharSequence value, int color, boolean top) {
        String text = String.valueOf(value);
        for (String[] icon : ICONS) {
            if (text.startsWith(icon[0])) {
                String rest = text.substring(icon[0].length());
                while (rest.length() > 0 && (rest.charAt(0) == '\uFE0F' || rest.charAt(0) == ' ' || rest.charAt(0) == '\n')) {
                    rest = rest.substring(1);
                }
                VektorIcon d = new VektorIcon(icon[1], color, dp(top ? 28 : rest.length() == 0 ? 24 : 20));
                d.setBounds(0, 0, d.size, d.size);
                view.setCompoundDrawables(top ? null : d, top ? d : null, null, null);
                view.setCompoundDrawablePadding(rest.length() == 0 ? 0 : dp(top ? 2 : 10));
                view.setText(rest);
                return;
            }
        }
        view.setCompoundDrawables(null, null, null, null);
        view.setText(value);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        canvas.save();
        canvas.translate(b.left, b.top);
        canvas.scale(b.width() / 24f, b.height() / 24f);
        canvas.drawPath(path, paint);
        canvas.restore();
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        paint.setColorFilter(filter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    @Override
    public int getIntrinsicWidth() {
        return size;
    }

    @Override
    public int getIntrinsicHeight() {
        return size;
    }
}
