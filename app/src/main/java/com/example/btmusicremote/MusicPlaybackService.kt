package com.example.btmusicremote

import android.app.*
import android.bluetooth.BluetoothDevice
import android.content.*
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.MediaStore
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.session.MediaButtonReceiver

data class Song(val id: Long, val title: String, val artist: String, val uri: Uri)

class MusicPlaybackService : Service() {

    private val CHANNEL_ID = "music_playback"
    private lateinit var mediaSession: MediaSessionCompat
    private var player: MediaPlayer? = null
    private var playlist: List<Song> = emptyList()
    private var currentIndex = 0
    private var bluetoothConnected = false
    private var preparedIndex = -1

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    bluetoothConnected = true
                    onBluetoothConnected()
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    bluetoothConnected = false
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        scanSongs()
        setupMediaSession()
        try {
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            }
            registerReceiver(btReceiver, filter)
        } catch (e: Exception) {}

        startForeground(2, buildNotification(isPlaying = false))
        if (playlist.isNotEmpty()) prepareTrack(0, autoplay = false)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        MediaButtonReceiver.handleIntent(mediaSession, intent)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        try { unregisterReceiver(btReceiver) } catch (e: Exception) {}
        player?.release()
        mediaSession.release()
        super.onDestroy()
    }

    private fun scanSongs() {
        val list = mutableListOf<Song>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, selection, null,
            "${MediaStore.Audio.Media.TITLE} ASC"
        )?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val uri = android.content.ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id
                )
                list.add(Song(id, c.getString(titleCol) ?: "Unknown", c.getString(artistCol) ?: "Unknown", uri))
            }
        }
        playlist = list
    }

    private fun prepareTrack(index: Int, autoplay: Boolean) {
        if (playlist.isEmpty()) return
        val safeIndex = ((index % playlist.size) + playlist.size) % playlist.size
        currentIndex = safeIndex
        player?.release()
        val song = playlist[safeIndex]
        player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            setDataSource(applicationContext, song.uri)
            setOnPreparedListener {
                preparedIndex = safeIndex
                updateMetadata(song)
                if (autoplay) startPlayback()
            }
            setOnCompletionListener { next() }
            prepareAsync()
        }
    }

    private fun onBluetoothConnected() {
        if (playlist.isEmpty()) { scanSongs(); if (playlist.isEmpty()) return }
        if (player?.isPlaying == true) return
        if (preparedIndex == currentIndex && player != null) {
            startPlayback()
        } else {
            prepareTrack(currentIndex, autoplay = true)
        }
    }

    private fun startPlayback() {
        player?.start()
        updatePlaybackState(PlaybackStateCompat.STATE_PLAYING)
        startForeground(2, buildNotification(isPlaying = true))
    }

    private fun pausePlayback() {
        if (player?.isPlaying == true) player?.pause()
        updatePlaybackState(PlaybackStateCompat.STATE_PAUSED)
        startForeground(2, buildNotification(isPlaying = false))
    }

    private fun next() {
        prepareTrack(currentIndex + 1, autoplay = true)
    }

    private fun previous() {
        prepareTrack(currentIndex - 1, autoplay = true)
    }

    private fun setupMediaSession() {
        mediaSession = MediaSessionCompat(this, "BtMusicRemote").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    if (player == null) prepareTrack(currentIndex, autoplay = true) else startPlayback()
                }
                override fun onPause() = pausePlayback()
                override fun onSkipToNext() = next()
                override fun onSkipToPrevious() = previous()
                override fun onStop() {
                    player?.stop()
                    updatePlaybackState(PlaybackStateCompat.STATE_STOPPED)
                }
            })
            setFlags(MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS)
            isActive = true
        }
        updatePlaybackState(PlaybackStateCompat.STATE_NONE)
    }

    private fun updatePlaybackState(state: Int) {
        val actions = PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or
                PlaybackStateCompat.ACTION_PLAY_PAUSE or PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or PlaybackStateCompat.ACTION_STOP
        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder().setActions(actions).setState(state, 0, 1f).build()
        )
    }

    private fun updateMetadata(song: Song) {
        mediaSession.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, song.title)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, song.artist)
                .build()
        )
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "Music Playback", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private fun buildNotification(isPlaying: Boolean): Notification {
        val title = if (playlist.isNotEmpty()) playlist[currentIndex].title else "No songs found"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(if (isPlaying) "Playing via Bluetooth" else "Ready - waiting for Bluetooth")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setStyle(androidx.media.app.NotificationCompat.MediaStyle().setMediaSession(mediaSession.sessionToken))
            .setOngoing(isPlaying)
            .build()
    }
}
