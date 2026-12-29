package org.sindibad.android.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToLong

/** The soundtrack player and effects mixer share the game's audio focus and lifecycle. */
class MusicEngine(context: Context) {
    private val audio = context.applicationContext.getSystemService(AudioManager::class.java)
    private val assets = context.applicationContext.assets
    private val lock = Object()
    private enum class Channel { Effect, Dialogue, Outcome }
    private class Voice(val samples: FloatArray, val at: Long, val channel: Channel)
    private val voices = ArrayList<Voice>()
    private var track: AudioTrack? = null
    private var written = 0L
    private var flushedAt = 0L
    private var musicHoldUntil = 0L
    private val main = Handler(Looper.getMainLooper())
    private val correctCue by lazy { AmbientSound.load(assets, "audio/correct.pcm") }
    private val wrongCue by lazy { AmbientSound.load(assets, "audio/wrong.pcm") }
    private val celebrationCue by lazy { AmbientSound.loop(assets, "audio/celebration.ogg")?.let { cue -> FloatArray(cue.size) { cue[it] / 32768f } } }
    /** Decodes the fanfare ahead of the first victory. Takes a moment: call it off the main thread. */
    internal fun warmUp() { celebrationCue }
    private var background: Soundtrack? = null
    private var backgroundPlayer: MediaPlayer? = null
    private var backgroundPrepared = false
    /** The music that was playing when the player left the game, and how far it was: it goes on from there. */
    private var left: Pair<Soundtrack, Int>? = null
    private val ambience = AmbientLoops()
    private var focus: AudioFocusRequest? = null
    private var focusPaused = false
    private var volume = 1f
    private var effectsLevel = 1f
    private var musicLevel = 1f
    private var enabled = false

    private val pianoCache = object : LruCache<String, FloatArray>(2 * 1024 * 1024) {
        override fun sizeOf(key: String, value: FloatArray) = value.size * Float.SIZE_BYTES
    }
    fun pianoNote(note: String) = pianoCache.get(note) ?: Synth.piano(note).also { pianoCache.put(note, it) }

    /** Called on the main thread by the activity lifecycle and the profile sound setting. */
    fun setEnabled(value: Boolean) = synchronized(lock) {
        enabled = value
        if (!value) {
            val track = background
            val player = backgroundPlayer
            if (track != null && player != null && backgroundPrepared) left = runCatching { track to player.currentPosition }.getOrNull()
            background = null
            releaseBackground()
            ambience.set(null, null)
            closeOutput()
        }
    }

    internal fun setVolumes(effects: Float, music: Float) = synchronized(lock) {
        effectsLevel = if (effects.isFinite()) effects.coerceIn(0f, 1f) else 1f
        musicLevel = if (music.isFinite()) music.coerceIn(0f, 1f) else 1f
        if (backgroundPrepared) backgroundPlayer?.let { player ->
            val gain = (background?.gain ?: 0f) * volume * musicLevel
            runCatching { player.setVolume(gain, gain) }
        }
        if (effectsLevel == 0f && musicHoldUntil > written) {
            voices.removeAll { it.channel == Channel.Outcome }
            musicHoldUntil = 0
            resumeBackground()
        }
    }

    internal fun setBackground(soundtrack: Soundtrack?) = synchronized(lock) {
        if (!enabled && soundtrack != null) return@synchronized
        if (background == soundtrack) return@synchronized
        releaseBackground()
        background = soundtrack
        if (soundtrack != null && left?.first != soundtrack) left = null
        if (soundtrack != null && !focusPaused && requestFocus(GAME_FOCUS)) {
            resumeBackground()
        }
        releaseFocusIfIdle()
        lock.notifyAll()
    }

    internal fun setAmbience(waves: ShortArray?, people: ShortArray?) = synchronized(lock) {
        if (!enabled && (waves != null || people != null)) return@synchronized
        ambience.set(waves, people)
        if (ambience.active) ensureOpen()
        releaseFocusIfIdle()
        lock.notifyAll()
    }

    /** The ship at sea, told with every frame: see [ShipWash]. */
    internal fun sailing(way: Float, plunge: Float) {
        val silent = !ambience.ship.active
        ambience.ship.follow(way, plunge)
        if (silent && ambience.ship.active) synchronized(lock) {
            if (enabled) ensureOpen()
            lock.notifyAll()
        }
    }

    /** Plays a score now (or after a delay), mixed with any other notes. */
    fun play(score: Score, delay: Double = 0.0) = play(score, delay, Channel.Effect)

    internal fun playOutcome(score: Score) = play(score, 0.0, Channel.Outcome)

    internal fun answer(correct: Boolean) {
        val cue = if (correct) correctCue else wrongCue
        if (cue != null) playSamples(cue)
        else if (correct) play(JourneySound.good) else playSamples(JourneySound.bad)
    }

    /** Give the stage victory its own musical moment, then resume the scene's track. */
    internal fun celebrate() = synchronized(lock) {
        if (!enabled || focusPaused || effectsLevel == 0f || !ensureOpen()) return@synchronized
        val cue = celebrationCue
        voices.clear()
        val duration = if (cue != null) {
            voices += Voice(cue, written, Channel.Outcome)
            cue.size.toLong()
        } else {
            for (hit in JourneySound.win.hits) voices += Voice(hit.samples,
                written + (hit.at * Synth.RATE).roundToLong(), Channel.Outcome)
            (JourneySound.win.seconds * Synth.RATE).roundToLong()
        }
        musicHoldUntil = written + duration + Synth.RATE / 7
        pauseBackground()
        lock.notifyAll()
    }
    internal fun speak(score: Score) = play(score, 0.0, Channel.Dialogue)
    internal fun stopSpeaking() = synchronized(lock) { voices.removeAll { it.channel == Channel.Dialogue } }

    /** Plays a score and returns once it is heard, so that a movement can start with it: opening the speaker takes a while. */
    internal suspend fun playHeard(score: Score) {
        val start = queue(score, 0.0, Channel.Effect) ?: return
        withTimeoutOrNull(700) {
            while (synchronized(lock) { track?.let { flushedAt + it.playbackHeadPosition <= start } == true }) delay(8)
        }
    }

    private fun play(score: Score, delay: Double, channel: Channel) { queue(score, delay, channel) }

    /** The place of the score in the output, or null when it is not played. */
    private fun queue(score: Score, delay: Double, channel: Channel): Long? = synchronized(lock) {
        if (!enabled || focusPaused || effectsLevel == 0f || musicHoldUntil > written || score.hits.isEmpty() || !ensureOpen()) return@synchronized null
        val base = written + (delay * Synth.RATE).toLong()
        for (h in score.hits) voices += Voice(h.samples, base + (h.at * Synth.RATE).roundToLong(), channel)
        lock.notifyAll()
        base
    }

    fun playNote(note: String) = playSamples(pianoNote(note))
    fun playSamples(samples: FloatArray) = play(Score(listOf(Hit(0.0, samples)), emptyList(), samples.size.toDouble() / Synth.RATE))

    /** Stops a lesson's queued sounds without stopping the scene music. */
    fun stop() { synchronized(lock) { voices.removeAll { it.channel == Channel.Effect } } }

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()

    /** Stream the full stereo track from the APK. Only the current track has a decoder. */
    private fun resumeBackground() {
        val soundtrack = background ?: return
        if (!enabled || focusPaused || focus == null || musicHoldUntil > written) return
        try {
            val current = backgroundPlayer
            if (current == null) {
                val player = MediaPlayer().also { backgroundPlayer = it }
                player.setAudioAttributes(attributes)
                assets.openFd(soundtrack.asset).use { file ->
                    player.setDataSource(file.fileDescriptor, file.startOffset, file.length)
                }
                player.setOnPreparedListener { prepared ->
                    synchronized(lock) {
                        if (backgroundPlayer === prepared) {
                            backgroundPrepared = true
                            left?.let { (_, place) -> prepared.seekTo(place.toLong(), MediaPlayer.SEEK_CLOSEST) }
                            left = null
                            resumeBackground()
                        }
                    }
                }
                player.setOnErrorListener { failed, what, extra ->
                    synchronized(lock) {
                        if (backgroundPlayer === failed) {
                            Log.w("SindibadAudio", "Soundtrack playback failed ($what, $extra)")
                            clearBackground()
                        }
                    }
                    true
                }
                player.prepareAsync()
            } else if (backgroundPrepared) {
                val gain = soundtrack.gain * volume * musicLevel
                current.setVolume(gain, gain)
                current.isLooping = true
                if (!current.isPlaying) current.start()
            }
        } catch (error: Exception) {
            Log.w("SindibadAudio", "Could not play ${soundtrack.asset}", error)
            clearBackground()
        }
    }

    private fun pauseBackground() {
        if (backgroundPrepared) backgroundPlayer?.let { player ->
            runCatching { if (player.isPlaying) player.pause() }
        }
    }

    private fun releaseBackground() {
        val player = backgroundPlayer
        backgroundPlayer = null
        backgroundPrepared = false
        player?.let { runCatching { it.release() } }
    }

    private fun clearBackground() {
        background = null
        releaseBackground()
        releaseFocusIfIdle()
        lock.notifyAll()
    }

    private fun releaseFocusIfIdle() {
        if (background == null && !ambience.active && voices.isEmpty() &&
            track?.playState != AudioTrack.PLAYSTATE_PLAYING) releaseCueFocus()
    }

    private val holdsGameFocus get() = focus?.focusGain == GAME_FOCUS

    /** A lone cue gives focus back at once. The scene's focus stays until the player leaves the game
     * ([setEnabled] false), so their own music does not start and stop between screens. */
    private fun releaseCueFocus() { if (!holdsGameFocus) abandonFocus() }

    private fun requestFocus(kind: Int): Boolean {
        if (focus?.focusGain == kind) return true
        abandonFocus()
        lateinit var request: AudioFocusRequest
        val listener = AudioManager.OnAudioFocusChangeListener { change ->
            synchronized(lock) {
                if (focus !== request) return@synchronized
                when (change) {
                    AudioManager.AUDIOFOCUS_LOSS -> closeOutput()
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                        focusPaused = true
                        voices.clear()
                        musicHoldUntil = 0
                        pauseTrack()
                        pauseBackground()
                    }
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                        volume = .3f
                        resumeBackground()
                    }
                    AudioManager.AUDIOFOCUS_GAIN -> {
                        focusPaused = false
                        volume = 1f
                        resumeBackground()
                        if (ambience.active && track == null) ensureOpen()
                        lock.notifyAll()
                    }
                }
            }
        }
        request = AudioFocusRequest.Builder(kind).setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener(listener).setWillPauseWhenDucked(false).build()
        if (audio?.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            pauseTrack()
            pauseBackground()
            return false
        }
        focus = request
        return true
    }

    private fun ensureOpen(): Boolean {
        if (focusPaused) return false // Wait for Android to return focus.
        val kind = if (background != null || ambience.active || holdsGameFocus) GAME_FOCUS else AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
        val restartMusic = focus?.focusGain != kind || backgroundPlayer == null
        if (!requestFocus(kind)) return false
        if (restartMusic) resumeBackground()
        // A failed decoder may have released focus before this cue was queued.
        if (focus == null && !requestFocus(kind)) return false
        if (track != null) return true
        val min = AudioTrack.getMinBufferSize(Synth.RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val t = runCatching {
            AudioTrack.Builder().setAudioAttributes(attributes)
                .setAudioFormat(AudioFormat.Builder().setSampleRate(Synth.RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(maxOf(min, CHUNK * 2 * 4)).setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY).build()
        }.getOrNull()
        if (t == null || t.state != AudioTrack.STATE_INITIALIZED) {
            t?.release()
            if (background == null) releaseCueFocus()
            return false
        }
        track = t
        Thread({ loop(t) }, "sindibad-audio").start()
        return true
    }

    private fun loop(t: AudioTrack) {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            val mix = FloatArray(CHUNK)
            val pcm = ShortArray(CHUNK)
            var quiet = 0
            while (true) {
                synchronized(lock) {
                    // Drain the cue buffer, then sleep without holding the audio writer open.
                    if (voices.isEmpty() && !ambience.active && musicHoldUntil <= written) quiet += CHUNK else quiet = 0
                    if (track === t && quiet >= Synth.RATE / 4 && !focusPaused) {
                        pauseTrack()
                        if (background == null) releaseCueFocus()
                        while (track === t && voices.isEmpty() && !ambience.active) lock.wait()
                        quiet = 0
                    }
                    while (track === t && (focus == null || focusPaused)) lock.wait()
                    if (track !== t) return
                    if (t.playState != AudioTrack.PLAYSTATE_PLAYING) t.play()

                    mix.fill(0f)
                    ambience.addTo(mix)
                    val it = voices.iterator()
                    while (it.hasNext()) {
                        val v = it.next()
                        val offset = (v.at - written).toInt()
                        if (offset >= CHUNK) continue
                        val to = minOf(v.samples.size, CHUNK - offset)
                        for (i in maxOf(0, -offset) until to) mix[i + offset] += v.samples[i] * EFFECT_GAIN
                        if (to >= v.samples.size) it.remove()
                    }
                    written += CHUNK
                    if (musicHoldUntil != 0L && written >= musicHoldUntil) {
                        musicHoldUntil = 0
                        main.post { synchronized(lock) { resumeBackground() } }
                    }
                    for (i in pcm.indices) pcm[i] = (Synth.limit(mix[i] * volume) * effectsLevel * 32767f).toInt().toShort()
                }
                if (t.write(pcm, 0, pcm.size) < 0) return
            }
        } catch (_: IllegalStateException) {
            // Some routes disconnect the AudioTrack. The next interaction can reopen it.
        } finally {
            synchronized(lock) {
                if (track === t) {
                    val wasCelebrating = musicHoldUntil != 0L
                    discardTrack()
                    if (background == null) releaseCueFocus()
                    else if (wasCelebrating) main.post { synchronized(lock) { resumeBackground() } }
                    lock.notifyAll()
                }
            }
            t.release()
        }
    }

    private fun pauseTrack() {
        track?.let { runCatching { it.pause(); it.flush() } }
        flushedAt = written // A flush sets the playback position back to 0.
    }

    private fun abandonFocus() {
        focus?.let { audio?.abandonAudioFocusRequest(it) }
        focus = null
        focusPaused = false
        volume = 1f
    }

    private fun discardTrack() {
        pauseTrack() // Unblocks a write in progress. Only the writer releases its track.
        track = null
        voices.clear()
        written = 0
        flushedAt = 0
        musicHoldUntil = 0
    }

    private fun closeOutput() {
        discardTrack()
        pauseBackground()
        abandonFocus()
        lock.notifyAll()
    }

    private companion object {
        /** Temporary, so the player's own music or podcast resumes when they leave the game. A permanent
         * request (AUDIOFOCUS_GAIN) tells the other app to stop for good. */
        const val GAME_FOCUS = AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
        const val CHUNK = 512
        const val EFFECT_GAIN = 1.6f
    }
}
