package org.telegram.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.LruCache;
import android.widget.ImageView;

import org.telegram.messenger.ApplicationLoader;

import java.io.InputStream;

/** The painted pictures (gifts, badges, coin, cover) kept in assets/vektor. */
class VektorArt {

    private static final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(16 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };
    private static final RectF rect = new RectF();

    static Bitmap get(String name) {
        Bitmap b = cache.get(name);
        if (b == null) {
            try (InputStream in = ApplicationLoader.applicationContext.getAssets().open("vektor/" + name + ".webp")) {
                b = BitmapFactory.decodeStream(in);
                if (b != null) {
                    cache.put(name, b);
                }
            } catch (Exception ignore) {
            }
        }
        return b;
    }

    /** Draws a square picture centred at cx, cy. UI thread only. */
    static void draw(Canvas canvas, Paint paint, String name, float cx, float cy, float size) {
        Bitmap b = get(name);
        if (b != null) {
            paint.setFilterBitmap(true);
            rect.set(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2);
            canvas.drawBitmap(b, null, rect, paint);
        }
    }

    static ImageView image(Context context, String name) {
        ImageView view = new ImageView(context);
        view.setImageBitmap(get(name));
        return view;
    }
}
