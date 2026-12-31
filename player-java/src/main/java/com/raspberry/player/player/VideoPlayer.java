package com.raspberry.player.player;

import android.content.Context;
import android.graphics.Color;
import android.net.Uri;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;

import com.raspberry.player.listener.VideoListener;

import java.io.IOException;
import java.util.Map;

/**
 * 播放门面（Media3 版）。
 *
 * 对外 API 与 ijkplayer 时代保持一致，PlayerActivity 无需感知底层变化：
 * 内部由 PlayerView + ExoPlayer 替代自建 SurfaceView + IjkMediaPlayer，
 * 音频焦点改由 ExoPlayer 内置处理（setHandleAudioFocus）。
 */
public class VideoPlayer extends FrameLayout {

    private ExoPlayer mPlayer = null;
    private PlayerView mPlayerView;

    private Context mContext;
    private String mPath;
    private Map<String, String> mHeader;
    private boolean mEnableMediaCodec = true;

    private VideoListener mListener;

    public VideoPlayer(@NonNull Context context) {
        this(context, null);
    }

    public VideoPlayer(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public VideoPlayer(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        mContext = context;
        setBackgroundColor(Color.BLACK);

        mPlayerView = new PlayerView(mContext);
        mPlayerView.setLayoutParams(new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        addView(mPlayerView, 0);
    }

    private ExoPlayer createPlayer() {
        DefaultHttpDataSource.Factory httpFactory = new DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true);
        if (mHeader != null && !mHeader.isEmpty()) {
            httpFactory.setDefaultRequestProperties(mHeader);
        }
        DataSource.Factory dataSourceFactory =
                new DefaultDataSource.Factory(mContext, httpFactory);

        DefaultRenderersFactory renderersFactory = new DefaultRenderersFactory(mContext);
        if (!mEnableMediaCodec) {
            // 仅当显式关闭硬解时偏好软件解码器；默认由 ExoPlayer 偏好硬解
            renderersFactory.setMediaCodecSelector(MediaCodecSelector.PREFER_SOFTWARE);
        }

        return new ExoPlayer.Builder(mContext)
                .setRenderersFactory(renderersFactory)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(dataSourceFactory))
                // 第二个参数 true：由 ExoPlayer 接管音频焦点（替代手写 AudioFocusHelper）
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setContentType(C.CONTENT_TYPE_MOVIE)
                        .setUsage(C.USAGE_MEDIA)
                        .build(), true)
                .build();
    }

    private void setListener(ExoPlayer player) {
        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (mListener == null) {
                    return;
                }
                if (playbackState == Player.STATE_READY) {
                    mListener.onPrepared();
                } else if (playbackState == Player.STATE_BUFFERING) {
                    mListener.onBufferingUpdate(player.getBufferedPercentage());
                }
            }

            @Override
            public void onPlayerError(androidx.media3.common.PlaybackException error) {
                if (mListener != null) {
                    mListener.onError(error);
                }
            }

            @Override
            public void onVideoSizeChanged(@NonNull VideoSize videoSize) {
                if (mListener != null) {
                    mListener.onVideoSizeChanged(videoSize.width, videoSize.height);
                }
            }

            @Override
            public void onPositionDiscontinuity(@NonNull Player.PositionInfo oldPosition,
                                                @NonNull Player.PositionInfo newPosition,
                                                int reason) {
                if (mListener != null && reason == Player.DISCONTINUITY_REASON_SEEK) {
                    mListener.onSeekComplete();
                }
            }
        });
    }

    public void setVideoListener(VideoListener listener) {
        mListener = listener;
    }

    /** 是否开启硬解码，默认开启；须在 load() 前设置 */
    public void setEnableMediaCodec(boolean isEnable) {
        mEnableMediaCodec = isEnable;
    }

    public void setPath(String path) {
        setPath(path, null);
    }

    public void setPath(String path, Map<String, String> header) {
        mPath = path;
        mHeader = header;
    }

    //开始加载视频
    public void load() throws IOException {
        if (mPath == null || mPath.isEmpty()) {
            throw new IOException("VideoPlayer.load: path is empty");
        }
        if (mPlayer == null) {
            mPlayer = createPlayer();
            setListener(mPlayer);
            mPlayerView.setPlayer(mPlayer);
        } else {
            mPlayer.stop();
        }
        mPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(mPath)));
        mPlayer.prepare();
    }

    public void start() {
        if (mPlayer != null) {
            mPlayer.play();
        }
    }

    public void release() {
        if (mPlayer != null) {
            mPlayerView.setPlayer(null);
            mPlayer.release();
            mPlayer = null;
        }
    }

    public void pause() {
        if (mPlayer != null) {
            mPlayer.pause();
        }
    }

    public void stop() {
        if (mPlayer != null) {
            mPlayer.stop();
        }
    }

    public void reset() {
        if (mPlayer != null) {
            mPlayer.pause();
            mPlayer.seekTo(0);
        }
    }

    public long getDuration() {
        if (mPlayer != null && mPlayer.getDuration() != C.TIME_UNSET) {
            return mPlayer.getDuration();
        }
        return 0;
    }

    public long getCurrentPosition() {
        if (mPlayer != null) {
            return mPlayer.getCurrentPosition();
        }
        return 0;
    }

    public void seekTo(long l) {
        if (mPlayer != null) {
            mPlayer.seekTo(l);
        }
    }

    public boolean isPlaying() {
        return mPlayer != null && mPlayer.isPlaying();
    }
}
