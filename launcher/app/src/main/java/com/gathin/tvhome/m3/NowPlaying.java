package com.gathin.tvhome.m3;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.SystemClock;

import java.util.List;

/**
 * What the TV is playing, from Android's media sessions: Spotify, YouTube Music, a podcast app, anything that
 * reports to the system's Now Playing. Needs MediaListener's notification access; without it this stays quiet.
 * The listener hears of every change (another app starts, a track changes, play/pause) on the main thread.
 */
final class NowPlaying {
    interface Listener { void onNowPlaying(NowPlaying np); }

    // The current session, null when nothing is playing or paused.
    MediaController controller;
    String title, artist, album, pkg, appLabel;
    Bitmap art;
    boolean playing;
    private long position, duration, updated;
    private float speed;
    /** The session's metadata as last sent. Asking for it copies the cover from the player's app every time. */
    private MediaMetadata data;
    private boolean stopped;

    private final Context context;
    private final Handler main;
    private final Listener listener;
    private MediaSessionManager msm;
    private final ComponentName access;
    private final MediaSessionManager.OnActiveSessionsChangedListener sessions = l -> pick(l);
    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState s) { read(); }
        @Override public void onMetadataChanged(MediaMetadata m) { data = m; read(); }
        @Override public void onSessionDestroyed() { refresh(); }
    };

    NowPlaying(Context c, Handler main, Listener l) {
        context = c;
        this.main = main;
        listener = l;
        access = new ComponentName(c, MediaListener.class);
    }

    /** Opens the player's own "now playing" screen, or else the app; false when neither opens. */
    boolean open(android.app.Activity from) {
        if (controller == null) return false;
        android.app.PendingIntent pi = controller.getSessionActivity();
        if (pi != null) try {
            // Android 14 blocks that link unless the sender (us, in front) lends it permission to start an activity;
            // without the opt-in it was silently dropped.
            android.os.Bundle o = null;
            if (android.os.Build.VERSION.SDK_INT >= 34) o = android.app.ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                            android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle();
            pi.send(from, 0, null, null, null, null, o);
            return true;
        } catch (android.app.PendingIntent.CanceledException ignored) { }
        android.content.pm.PackageManager pm = from.getPackageManager();
        android.content.Intent i = pm.getLeanbackLaunchIntentForPackage(controller.getPackageName());
        if (i == null) i = pm.getLaunchIntentForPackage(controller.getPackageName());
        if (i == null) return false;
        try {
            from.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    /** Starts listening; false when the launcher has no notification access yet. */
    boolean start() {
        msm = (MediaSessionManager) context.getSystemService(Context.MEDIA_SESSION_SERVICE);
        if (msm == null) return false;
        stopped = false;
        try {
            msm.addOnActiveSessionsChangedListener(sessions, access, main);
            pick(msm.getActiveSessions(access));
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }

    void stop() {
        stopped = true;
        if (msm != null) try { msm.removeOnActiveSessionsChangedListener(sessions); } catch (RuntimeException ignored) { }
        if (controller != null) controller.unregisterCallback(callback);
        controller = null;
        data = null;
    }

    void refresh() {
        if (msm == null || stopped) return;
        try { pick(msm.getActiveSessions(access)); } catch (SecurityException ignored) { }
    }

    /** The session to show: one that is playing, else one that is paused; never our own or a stopped one. */
    private void pick(List<MediaController> list) {
        if (stopped) return;                          // a change already on its way when we stopped listening
        MediaController best = null;
        MediaMetadata bestData = null;
        if (list != null) for (MediaController m : list) {
            if (context.getPackageName().equals(m.getPackageName())) continue;
            PlaybackState s = m.getPlaybackState();
            int st = s == null ? PlaybackState.STATE_NONE : s.getState();
            boolean plays = st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING;
            if (!plays && (best != null || st != PlaybackState.STATE_PAUSED)) continue;
            boolean same = data != null && controller != null && m.getSessionToken().equals(controller.getSessionToken());
            MediaMetadata md = same ? data : m.getMetadata();
            if (md == null) continue;
            best = m;
            bestData = md;
            if (plays) break;
        }
        if (best == null && controller == null) return;
        if (best == null || controller == null || !best.getSessionToken().equals(controller.getSessionToken())) {
            if (controller != null) controller.unregisterCallback(callback);
            controller = best;
            if (best != null) best.registerCallback(callback, main);
        }
        data = bestData;
        read();
    }

    private void read() {
        MediaController m = controller;
        PlaybackState s = m == null ? null : m.getPlaybackState();
        int st = s == null ? PlaybackState.STATE_NONE : s.getState();
        if (m == null || data == null || st == PlaybackState.STATE_NONE || st == PlaybackState.STATE_STOPPED
                || st == PlaybackState.STATE_ERROR) {
            boolean had = title != null;
            title = null;
            art = null;
            if (m != null && (st == PlaybackState.STATE_STOPPED || st == PlaybackState.STATE_NONE)) refreshLater();
            if (had) listener.onNowPlaying(this);
            return;
        }
        MediaMetadata md = data;
        title = first(md, MediaMetadata.METADATA_KEY_DISPLAY_TITLE, MediaMetadata.METADATA_KEY_TITLE);
        artist = first(md, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, MediaMetadata.METADATA_KEY_ARTIST,
                MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
        album = first(md, MediaMetadata.METADATA_KEY_ALBUM, MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION);
        Bitmap b = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (b == null) b = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (b == null) b = md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        art = b;
        duration = md.getLong(MediaMetadata.METADATA_KEY_DURATION);
        playing = st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING;
        position = s.getPosition();
        updated = s.getLastPositionUpdateTime();
        speed = s.getPlaybackSpeed();
        pkg = m.getPackageName();
        appLabel = label(pkg);
        listener.onNowPlaying(this);
    }

    /** A stopped session can still be listed for a moment; look again once it is gone. */
    private void refreshLater() { main.postDelayed(this::refresh, 1500); }

    /** How far into the track, 0 to 1, or -1 when the app gives no length. */
    float progress() {
        if (duration <= 0) return -1;
        long pos = position;
        if (playing && updated > 0) pos += (long) ((SystemClock.elapsedRealtime() - updated) * (speed == 0 ? 1 : speed));
        return Math.max(0f, Math.min(1f, pos / (float) duration));
    }

    boolean active() { return title != null; }

    private String label(String p) {
        try {
            PackageManager pm = context.getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(p, 0)));
        } catch (Exception e) {
            return p;
        }
    }

    private static String first(MediaMetadata md, String... keys) {
        for (String k : keys) {
            CharSequence v = md.getText(k);
            if (v != null && v.length() > 0) return v.toString();
        }
        return null;
    }
}
