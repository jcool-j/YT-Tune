package com.hasharferyf.yttune

import android.app.*
import android.content.*
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.*
import androidx.core.content.ContextCompat

internal class PlaybackService : Service() {
    companion object {
        // The player belongs to the visible task. Never recreate it from a stale service intent.
        var control: ((String) -> Unit)? = null
        private const val CHANNEL = "playback"
    }
    private lateinit var session: MediaSession
    private val handler = Handler(Looper.getMainLooper())
    private val expire = Runnable { stopSelf() }
    private val unplug = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) control?.invoke("pause")
        }
    }
    override fun onBind(intent: Intent?) = null
    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java)!!.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW))
        session = MediaSession(this, "YT Tune")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() { control?.invoke("play") }
            override fun onPause() { control?.invoke("pause") }
            override fun onStop() { stopPlayback() }
        })
        session.setMetadata(MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, getString(R.string.app_name)).build())
        session.isActive = true
        ContextCompat.registerReceiver(this, unplug, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED)
    }
    private fun stopPlayback() {
        control?.invoke("pause")
        stopSelf()
    }
    private fun button(action: String, icon: Int, label: Int): Notification.Action {
        val pi = PendingIntent.getService(this, icon, Intent(this, javaClass).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, icon),
            getString(label), pi).build()
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        handler.removeCallbacks(expire)
        val action = intent?.action
        if (control == null || action == "stop") {
            stopPlayback()
            return START_NOT_STICKY
        }
        if (action == "play" || action == "pause") control?.invoke(action)
        val playing = action == "playing" || action == "play"
        val state = if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
        session.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP)
            .setState(state, PlaybackState.PLAYBACK_POSITION_UNKNOWN, if (playing) 1f else 0f).build())
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)
        session.setSessionActivity(open)
        val toggle = if (playing) button("pause", android.R.drawable.ic_media_pause, R.string.pause_media)
            else button("play", android.R.drawable.ic_media_play, R.string.play_media)
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.upstream_credit))
            .setContentIntent(open).setOnlyAlertOnce(true).setOngoing(playing)
            .addAction(toggle).addAction(button("stop", android.R.drawable.ic_delete, R.string.stop_media))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0,1))
            .build()
        startForeground(23, notification)
        if (!playing) handler.postDelayed(expire, 60000L)
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        handler.removeCallbacks(expire)
        unregisterReceiver(unplug)
        session.release()
        super.onDestroy()
    }
}
