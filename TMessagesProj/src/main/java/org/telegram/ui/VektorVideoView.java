package org.telegram.ui;

import android.content.Context;
import android.net.Uri;
import android.view.Gravity;
import android.view.TextureView;
import android.widget.FrameLayout;

import androidx.media3.common.Player;

import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.ui.Components.VideoPlayer;

/** One streaming video, kept in proportion. */
public class VektorVideoView extends FrameLayout {

    public interface Listener {
        void onEnded();
    }

    private final TextureView texture;
    private VideoPlayer player;
    private float ratio = 16f / 9f;
    private float speed = 1f;
    private boolean loop;
    public Listener listener;

    public VektorVideoView(Context context) {
        super(context);
        setBackgroundColor(0xFF000000);
        texture = new TextureView(context);
        addView(texture, new LayoutParams(-1, -1, Gravity.CENTER));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(w, h);
        int tw = w, th = (int) (w / ratio);
        if (th > h) {
            th = h;
            tw = (int) (h * ratio);
        }
        texture.measure(MeasureSpec.makeMeasureSpec(tw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(th, MeasureSpec.EXACTLY));
    }

    public void play(int account, VektorData.Item item, long from) {
        release();
        TextureViewReset();
        try {
            Uri uri = VideoPlayer.VideoUri.getUri(account, item.playDoc(), FileLoader.getInstance(account).getFileReference(item.msg));
            VideoPlayer p = new VideoPlayer();
            player = p;
            p.setDelegate(new VideoPlayer.VideoPlayerDelegate() {
                @Override
                public void onStateChanged(boolean playWhenReady, int playbackState) {
                    if (player == p && playbackState == Player.STATE_ENDED && !loop && listener != null) {
                        listener.onEnded();
                    }
                }

                @Override
                public void onError(VideoPlayer videoPlayer, Exception e) {
                    FileLog.e(e);
                }

                @Override
                public void onVideoSizeChanged(int width, int height, int unappliedRotationDegrees, float pixelWidthHeightRatio) {
                    if (width > 0 && height > 0) {
                        ratio = width * pixelWidthHeightRatio / height;
                        requestLayout();
                    }
                }

                @Override
                public void onRenderedFirstFrame() {
                }
            });
            p.setTextureView(texture);
            p.preparePlayer(uri, "other");
            p.setPlaybackSpeed(speed);
            p.setLooping(loop);
            if (from > 0) {
                p.seekTo(from);
            }
            p.play();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    /** A video file on the phone. */
    public void playFile(Uri uri) {
        release();
        VideoPlayer p = new VideoPlayer();
        player = p;
        p.setDelegate(new VideoPlayer.VideoPlayerDelegate() {
            @Override
            public void onStateChanged(boolean playWhenReady, int playbackState) {
            }

            @Override
            public void onError(VideoPlayer videoPlayer, Exception e) {
                FileLog.e(e);
            }

            @Override
            public void onVideoSizeChanged(int width, int height, int unappliedRotationDegrees, float pixelWidthHeightRatio) {
                if (width > 0 && height > 0) {
                    ratio = width * pixelWidthHeightRatio / height;
                    requestLayout();
                }
            }

            @Override
            public void onRenderedFirstFrame() {
            }
        });
        p.setTextureView(texture);
        p.preparePlayer(uri, "other");
        p.play();
    }

    public boolean isPlaying() {
        return player != null && player.isPlaying();
    }

    private void TextureViewReset() {
        texture.setAlpha(1f);
    }

    public void setLoop(boolean value) {
        loop = value;
        if (player != null) {
            player.setLooping(value);
        }
    }

    public void setSpeed(float value) {
        speed = value;
        if (player != null) {
            player.setPlaybackSpeed(value);
        }
    }

    public void toggle() {
        if (player != null) {
            if (player.isPlaying()) {
                player.pause();
            } else {
                player.play();
            }
        }
    }

    public void pause() {
        if (player != null) {
            player.pause();
        }
    }

    public void resume() {
        if (player != null) {
            player.play();
        }
    }

    public boolean hasPlayer() {
        return player != null;
    }

    public long position() {
        return player == null ? 0 : Math.max(0, player.getCurrentPosition());
    }

    public long duration() {
        return player == null ? 0 : Math.max(0, player.getDuration());
    }

    public void seek(long to) {
        if (player != null) {
            player.seekTo(to);
        }
    }

    public void release() {
        if (player != null) {
            VideoPlayer p = player;
            player = null;
            p.releasePlayer(true);
        }
    }
}
