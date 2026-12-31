package com.raspberry.player.listener;

import androidx.media3.common.PlaybackException;

/**
 * 播放器回调（Media3 版）。原实现继承了 ijkplayer 的 IMediaPlayer.On*Listener，
 * 现改为自有接口，由 VideoPlayer 内部的 Player.Listener 适配。
 */
public interface VideoListener {

    /** 播放器准备就绪（STATE_READY），可起播 */
    void onPrepared();

    /** 播放完成 */
    void onCompletion();

    /** 播放错误 */
    void onError(PlaybackException error);

    /** 缓冲中，percent 为已缓冲百分比（0-100），-1 表示未知 */
    void onBufferingUpdate(int percent);

    /** 视频尺寸变化 */
    void onVideoSizeChanged(int width, int height);

    /** seek 完成 */
    void onSeekComplete();
}
