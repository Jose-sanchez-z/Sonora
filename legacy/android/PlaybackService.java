package com.sonora.player;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import androidx.media3.common.*;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.audio.*;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;

public class PlaybackService extends MediaSessionService {
  static PlaybackService active;
  MediaSession session;
  ExoPlayer player;
  PlaybackAudioProcessor primaryEq = new PlaybackAudioProcessor(), overlapEq;
  double[] gains = new double[5];

  ExoPlayer createPlayer(PlaybackAudioProcessor processor) {
    processor.setBands(gains);
    DefaultRenderersFactory renderers =
        new DefaultRenderersFactory(this) {
          @Override
          protected AudioSink buildAudioSink(
              Context context, boolean useFloat, boolean playbackParams) {
            return new DefaultAudioSink.Builder(context)
                .setAudioProcessors(new AudioProcessor[] {processor})
                .build();
          }
        };
    return new ExoPlayer.Builder(this, renderers).build();
  }

  final Handler handler = new Handler(Looper.getMainLooper());
  final Runnable stopTimer = () -> player.pause();
  boolean endSleep;
  int fadeSeconds;
  long lastPosition, heardMs;
  boolean counted;

  void trackListen() {
    MediaItem item = player.getCurrentMediaItem();
    if (item == null) return;
    long pos = player.getCurrentPosition(), delta = pos - lastPosition;
    lastPosition = pos;
    if (player.isPlaying() && delta >= 0 && delta < 1500) heardMs += delta;
    long duration = player.getDuration();
    if (!counted && heardMs >= Math.min(30000, duration > 0 ? duration / 2 : 30000)) {
      counted = true;
      android.content.SharedPreferences stats = getSharedPreferences("listenTotals", 0);
      stats.edit().putLong(item.mediaId, stats.getLong(item.mediaId, 0) + 1).apply();
    }
  }

  ExoPlayer overlap;
  String overlapId;

  void clearOverlap() {
    if (overlap != null) {
      overlap.release();
      overlap = null;
    }
    if (player != null) player.setVolume(1f);
  }

  final Runnable transition =
      new Runnable() {
        @Override
        public void run() {
          trackListen();
          long remaining = player.getDuration() - player.getCurrentPosition();
          int next = player.getNextMediaItemIndex();
          if (player.isPlaying()
              && !endSleep
              && fadeSeconds > 0
              && remaining > 0
              && remaining <= fadeSeconds * 1000
              && next >= 0
              && player.getRepeatMode() != Player.REPEAT_MODE_ONE) {
            MediaItem item = player.getMediaItemAt(next);
            if (overlap == null) {
              overlapEq = new PlaybackAudioProcessor();
              overlap = createPlayer(overlapEq);
              overlapId = item.mediaId;
              overlap.setMediaItem(item);
              overlap.setVolume(0);
              overlap.setPlaybackParameters(player.getPlaybackParameters());
              overlap.prepare();
              overlap.play();
            }
            if (overlap.isPlaying()) {
              float fraction = Math.min(1f, overlap.getCurrentPosition() / (fadeSeconds * 1000f));
              player.setVolume(1f - fraction);
              overlap.setVolume(fraction);
            }
          } else if (overlap != null) clearOverlap();
          handler.postDelayed(this, 100);
        }
      };

  @Override
  public void onCreate() {
    super.onCreate();
    active = this;
    player = createPlayer(primaryEq);
    player.setAudioAttributes(AudioAttributes.DEFAULT, true);
    player.setHandleAudioBecomingNoisy(true);
    player.setWakeMode(C.WAKE_MODE_LOCAL);
    androidx.media3.session.DefaultMediaNotificationProvider provider =
        new androidx.media3.session.DefaultMediaNotificationProvider(this);
    provider.setSmallIcon(R.drawable.ic_stat_sonora);
    setMediaNotificationProvider(provider);
    session = new MediaSession.Builder(this, player).build();
    handler.post(transition);
    player.addListener(
        new Player.Listener() {
          @Override
          public void onMediaItemTransition(MediaItem item, int reason) {
            counted = false;
            heardMs = 0;
            lastPosition = player.getCurrentPosition();
            if (overlap != null) {
              long consumed = overlap.getCurrentPosition();
              boolean handoff =
                  item != null
                      && item.mediaId.equals(overlapId)
                      && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO;
              clearOverlap();
              if (handoff) player.seekTo(consumed);
            }
            if (endSleep && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
              player.pause();
              endSleep = false;
            }
          }
        });
  }

  void bands(org.json.JSONArray values) {
    if (values == null) return;
    for (int i = 0; i < 5; i++) gains[i] = Math.max(-12, Math.min(12, values.optDouble(i, 0)));
    primaryEq.setBands(gains);
    if (overlapEq != null) overlapEq.setBands(gains);
  }

  @Override
  public MediaSession onGetSession(MediaSession.ControllerInfo info) {
    return session;
  }

  @Override
  public void onDestroy() {
    handler.removeCallbacksAndMessages(null);
    clearOverlap();

    session.release();
    player.release();
    active = null;
    super.onDestroy();
  }
}
