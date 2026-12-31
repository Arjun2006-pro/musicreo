package com.reomusic.rust;

import android.app.*;
import android.content.*;
import android.media.*;
import android.media.session.*;
import android.net.Uri;
import android.os.*;
import android.widget.Toast;
import java.io.File;
import java.util.concurrent.*;
import java.util.function.Consumer;
import org.json.JSONObject;

/**
 * Android owns the decoder and media session. The Rust app chooses the track and playback action.
 */
public final class Player extends Service {
  private static final ExecutorService DISK = Executors.newSingleThreadExecutor();

  final class Link extends Binder {
    Player get() {
      return Player.this;
    }
  }

  @Override
  public IBinder onBind(Intent intent) {
    return new Link();
  }

  Consumer<JSONObject> observer;
  JSONObject state;
  private MediaPlayer audio;
  private MediaSession session;
  private AudioManager manager;
  private AudioFocusRequest focus;
  private boolean ready, closed, resumeOnGain, started;
  private final Handler handler = new Handler(Looper.getMainLooper());
  private final Runnable timer = () -> send("alarm", "");
  private final AudioAttributes attributes =
      new AudioAttributes.Builder()
          .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .build();
  private final BroadcastReceiver noisy =
      new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
          send("pause", "");
        }
      };

  @Override
  public void onCreate() {
    super.onCreate();
    getSystemService(NotificationManager.class)
        .createNotificationChannel(
            new NotificationChannel(
                "audio", getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW));
    manager = getSystemService(AudioManager.class);
    focus =
        new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener(
                change -> {
                  if (closed || state == null) return;
                  if (change == AudioManager.AUDIOFOCUS_GAIN) {
                    if (resumeOnGain) send("resume", "");
                  } else {
                    boolean transientLoss = change != AudioManager.AUDIOFOCUS_LOSS && playing();
                    send("pause", transientLoss ? "transient" : "");
                    resumeOnGain = transientLoss;
                  }
                },
                handler)
            .build();
    IntentFilter unplug = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
    if (Build.VERSION.SDK_INT >= 33) registerReceiver(noisy, unplug, RECEIVER_NOT_EXPORTED);
    else registerReceiver(noisy, unplug);
    session = new MediaSession(this, "Reo");
    session.setCallback(
        new MediaSession.Callback() {
          @Override
          public void onPlay() {
            send("resume", "");
          }

          @Override
          public void onPause() {
            send("pause", "");
          }

          @Override
          public void onSkipToNext() {
            send("next", "");
          }

          @Override
          public void onSkipToPrevious() {
            send("prev", "");
          }

          @Override
          public void onSeekTo(long pos) {
            seek((int) pos);
          }

          @Override
          public void onStop() {
            send("failed", "");
          }
        });
    DISK.execute(
        () -> {
          JSONObject result = Core.event("open", new File(getFilesDir(), "library.json").getPath());
          handler.post(
              () -> {
                if (closed) return;
                state = result;
                if (result.has("error")) toast(result.optString("error"));
                else send("state", "");
              });
        });
  }

  @Override
  public int onStartCommand(Intent i, int flags, int id) {
    if (i != null && i.getAction() != null && state != null) send(i.getAction(), "");
    if (!started) stopSelf(id);
    return START_NOT_STICKY;
  }

  boolean scanning;

  void importFiles(java.util.List<Uri> files) {
    if (scanning || closed) return;
    scanning = true;
    if (observer != null && state != null) observer.accept(state);
    DISK.execute(
        () -> {
          try {
            String payload =
                (files == null ? Library.scan(getContentResolver()) : Library.read(this, files))
                    .toString();
            JSONObject result = Core.event("import", payload);
            JSONObject saved = Core.event("save", "");
            handler.post(
                () -> {
                  scanning = false;
                  if (closed) return;
                  String notice = saved.optString("error", result.optString("notice"));
                  if (!notice.isEmpty()) toast(notice);
                  // Playback may have advanced while the media provider was busy.
                  send("state", "");
                });
          } catch (Exception ex) {
            handler.post(
                () -> {
                  scanning = false;
                  if (!closed) {
                    toast(getString(R.string.open_error));
                    send("state", "");
                  }
                });
          }
        });
  }

  private void toast(String message) {
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
  }

  private boolean playing() {
    return state != null && state.optBoolean("playing");
  }

  private float rate() {
    return (float) state.optDouble("rate", 1);
  }

  private JSONObject track() {
    return state.optJSONObject("track");
  }

  int position() {
    return ready && audio != null ? Math.max(0, audio.getCurrentPosition()) : 0;
  }

  int duration() {
    return ready && audio != null ? Math.max(0, audio.getDuration()) : 0;
  }

  void seek(int ms) {
    if (!ready || audio == null) return;
    audio.seekTo(Math.max(0, Math.min(ms, duration())), MediaPlayer.SEEK_CLOSEST);
  }

  void send(String op, String arg) {
    if (closed || state == null || state.has("error")) return;
    state = Core.event(op, arg);
    if (state.optBoolean("dirty"))
      DISK.execute(
          () -> {
            JSONObject saved = Core.event("save", "");
            if (saved.has("error")) handler.post(() -> toast(saved.optString("error")));
          });
    if (!state.optString("notice").isEmpty()) toast(state.optString("notice"));
    if (op.equals("sleep") || op.equals("state") || op.equals("alarm")) {
      handler.removeCallbacks(timer);
      long end = state.optLong("sleep");
      if (end > 0)
        handler.postDelayed(timer, Math.max(50, end * 1000 - System.currentTimeMillis() + 25));
    }
    String action = state.optString("action");
    if (!action.equals("none")) {
      resumeOnGain = false;
      try {
        switch (action) {
          case "load":
          case "resume":
            if (track() == null) break;
            if (!started) {
              startService(new Intent(this, Player.class));
              started = true;
            }
            session.setActive(true);
            publish();
            if (manager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
              send("pause", "");
              return;
            }
            if (action.equals("load") || audio == null) load();
            else if (ready) startAudio();
            break;
          case "speed":
            if (ready && playing()) startAudio();
            break;
          case "pause":
            if (ready && audio.isPlaying()) audio.pause();
            if (!arg.equals("transient")) manager.abandonAudioFocusRequest(focus);
            break;
          case "stop":
            releasePlayer();
            manager.abandonAudioFocusRequest(focus);
            session.setActive(false);
            stopForeground(STOP_FOREGROUND_REMOVE);
            started = false;
            stopSelf();
            break;
        }
      } catch (Exception ex) {
        failed();
        return;
      }
      publish();
    }
    if (observer != null) observer.accept(state);
  }

  private void load() throws java.io.IOException {
    releasePlayer();
    MediaPlayer p = new MediaPlayer();
    audio = p;
    p.setAudioAttributes(attributes);
    p.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
    p.setOnPreparedListener(
        m -> {
          if (audio != m) return;
          ready = true;
          try {
            if (playing()) startAudio();
            publish();
            if (observer != null) observer.accept(state);
          } catch (RuntimeException e) {
            failed();
          }
        });
    p.setOnCompletionListener(
        m -> {
          if (audio == m && playing()) send("ended", "");
        });
    p.setOnErrorListener(
        (m, what, extra) -> {
          if (audio == m) failed();
          return true;
        });
    p.setOnSeekCompleteListener(
        m -> {
          if (audio == m) publish();
        });
    p.setDataSource(this, Uri.parse(track().optString("uri")));
    p.prepareAsync();
  }

  private void startAudio() {
    try {
      audio.setPlaybackParams(audio.getPlaybackParams().setSpeed(rate()).setPitch(1));
    } catch (IllegalArgumentException e) {
      toast(getString(R.string.speed_error));
    }
    audio.start();
  }

  private void failed() {
    toast(getString(R.string.open_error));
    send("failed", "");
  }

  private void releasePlayer() {
    ready = false;
    if (audio != null) {
      audio.release();
      audio = null;
    }
  }

  private Notification.Action control(String action, int icon, int title) {
    Intent intent = new Intent(this, Player.class).setAction(action);
    return new Notification.Action.Builder(
            android.graphics.drawable.Icon.createWithResource(this, icon),
            getText(title),
            PendingIntent.getService(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        .build();
  }

  private void publish() {
    JSONObject t = track();
    if (!started || t == null) return;
    boolean active = playing();
    int mode =
        active
            ? (ready ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_BUFFERING)
            : PlaybackState.STATE_PAUSED;
    long actions =
        PlaybackState.ACTION_PLAY_PAUSE
            | PlaybackState.ACTION_PAUSE
            | PlaybackState.ACTION_PLAY
            | PlaybackState.ACTION_SKIP_TO_NEXT
            | PlaybackState.ACTION_SKIP_TO_PREVIOUS
            | PlaybackState.ACTION_SEEK_TO
            | PlaybackState.ACTION_STOP;
    session.setPlaybackState(
        new PlaybackState.Builder()
            .setState(mode, position(), active ? rate() : 0f)
            .setActions(actions)
            .build());
    String title = t.optString("title"), artist = t.optString("artist");
    session.setMetadata(
        new MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, ready ? duration() : t.optLong("ms"))
            .build());
    PendingIntent open =
        PendingIntent.getActivity(
            this,
            0,
            new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE);
    session.setSessionActivity(open);
    Notification n =
        new Notification.Builder(this, "audio")
            .setContentTitle(title)
            .setContentText(artist)
            .setSmallIcon(R.drawable.note)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(active)
            .addAction(control("prev", android.R.drawable.ic_media_previous, R.string.previous))
            .addAction(
                active
                    ? control("pause", android.R.drawable.ic_media_pause, R.string.pause)
                    : control("resume", android.R.drawable.ic_media_play, R.string.play))
            .addAction(control("next", android.R.drawable.ic_media_next, R.string.next))
            .setStyle(
                new Notification.MediaStyle()
                    .setMediaSession(session.getSessionToken())
                    .setShowActionsInCompactView(0, 1, 2))
            .build();
    if (active) startForeground(12, n);
    else {
      stopForeground(STOP_FOREGROUND_DETACH);
      getSystemService(NotificationManager.class).notify(12, n);
    }
  }

  @Override
  public void onDestroy() {
    closed = true;
    handler.removeCallbacksAndMessages(null);
    unregisterReceiver(noisy);
    manager.abandonAudioFocusRequest(focus);
    if (playing()) Core.event("pause", "");
    releasePlayer();
    session.release();
    getSystemService(NotificationManager.class).cancel(12);
    super.onDestroy();
  }
}
