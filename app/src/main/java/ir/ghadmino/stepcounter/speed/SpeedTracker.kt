package ir.ghadmino.stepcounter.speed

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import android.os.Build
import android.os.Looper
import android.os.SystemClock

class SpeedTracker(private val context: Context) {

    val currentSpeedKmh: Float
        get() = SpeedTrackerState.currentSpeedKmhFresh()

    val averageSpeedKmh: Float
        get() = SpeedTrackerState.averageSpeedKmh

    val minimumSpeedKmh: Float
        get() = SpeedTrackerState.minimumSpeedKmh

    val maximumSpeedKmh: Float
        get() = SpeedTrackerState.maximumSpeedKmh
    val activeMinutesToday: Int
        get() = SpeedTrackerState.activeMinutesToday
    val distanceMetersToday: Float
        get() = SpeedTrackerState.distanceMetersToday
    val isRunning: Boolean
        get() = SpeedTrackerState.isRunning

    @SuppressLint("MissingPermission")
    fun start(): Boolean = SpeedTrackerState.start(context.applicationContext)

    fun stop() {
        SpeedTrackerState.stop(context.applicationContext)
    }

    fun resetDailyStats() {
        SpeedTrackerState.reset(context.applicationContext)
    }
}

private object SpeedTrackerState {
    private const val PREFS = "ghadmino_speed"
    private const val KEY_DATE = "date"
    private const val KEY_TOTAL = "speed_total"
    private const val KEY_SAMPLES = "speed_samples"
    private const val KEY_MIN = "speed_min"
    private const val KEY_MAX = "speed_max"
    private const val KEY_ACTIVE_SECONDS = "active_seconds"
    private const val KEY_DISTANCE_METERS = "distance_meters"

    @Volatile var currentSpeedKmh: Float = 0f
        private set
    @Volatile var averageSpeedKmh: Float = 0f
        private set
    @Volatile var minimumSpeedKmh: Float = 0f
        private set
    @Volatile var maximumSpeedKmh: Float = 0f
        private set
    @Volatile var activeMinutesToday: Int = 0
        private set
    @Volatile var distanceMetersToday: Float = 0f
        private set
    val isRunning: Boolean get() = started

    private var started = false
    private var lastStartElapsed = 0L
    private var lastLocation: Location? = null
    private var lastSpeedTimeMillis = 0L
    private var lastElapsedNanos = 0L
    private var lastUpdateElapsed = 0L
    private var smoothedSpeedKmh = 0f

    fun currentSpeedKmhFresh(): Float =
        if (lastUpdateElapsed > 0L && SystemClock.elapsedRealtime() - lastUpdateElapsed > 6_000L) 0f
        else currentSpeedKmh

    @SuppressLint("MissingPermission")
    fun start(context: Context): Boolean {
        if (started) return true

        val fineGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!fineGranted && !coarseGranted) return false

        load(context)
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) = handleLocation(context, location)
            override fun onLocationChanged(locations: MutableList<Location>) {
                locations.lastOrNull()?.let { handleLocation(context, it) }
            }
            @Deprecated("Deprecated in Android")
            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }

        // Register each provider separately: GPS needs precise permission,
        // and one provider failing (e.g. approximate-only permission) must
        // not stop the others from delivering locations.
        val providers = mutableListOf<String>()
        if (fineGranted) providers += LocationManager.GPS_PROVIDER
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) providers += LocationManager.FUSED_PROVIDER
        providers += LocationManager.NETWORK_PROVIDER
        providers += LocationManager.PASSIVE_PROVIDER

        var registered = false
        for (provider in providers) {
            try {
                if (!manager.allProviders.contains(provider)) continue
                manager.requestLocationUpdates(provider, 1_000L, 0f, listener, Looper.getMainLooper())
                registered = true
            } catch (_: Exception) {
                // Provider unavailable / not permitted; try the next one.
            }
        }
        if (!registered) return false
        currentListener = listener
        locationManager = manager
        started = true

        // Seed with a fresh last-known location so speed shows at once.
        for (provider in providers) {
            try {
                val last = manager.getLastKnownLocation(provider) ?: continue
                val ageMs = System.currentTimeMillis() - last.time
                if (ageMs in 0..30_000L) { handleLocation(context, last); break }
            } catch (_: Exception) {
            }
        }
        return true
    }

    private var locationManager: LocationManager? = null
    private var currentListener: LocationListener? = null

    private fun handleLocation(context: Context, location: Location) {
        if (location.hasAccuracy() && location.accuracy > 100f) return

        val now = System.currentTimeMillis()
        val rawGpsSpeed = if (location.hasSpeed()) {
            max(0f, location.speed * 3.6f)
        } else 0f

        val previous = lastLocation
        val seconds = if (lastElapsedNanos > 0L && location.elapsedRealtimeNanos > lastElapsedNanos) {
            (location.elapsedRealtimeNanos - lastElapsedNanos) / 1_000_000_000f
        } else if (lastSpeedTimeMillis > 0L) {
            (now - lastSpeedTimeMillis) / 1000f
        } else 0f

        var calculatedSpeed = 0f
        if (previous != null && seconds >= 0.5f && seconds <= 10f) {
            val meters = previous.distanceTo(location)
            // Ignore sub-3m GPS jitter when deriving speed from distance.
            if (meters >= 3f) {
                calculatedSpeed = (meters / seconds) * 3.6f
            }
        }

        var speed = when {
            rawGpsSpeed > 0.2f && calculatedSpeed > 0.2f ->
                (rawGpsSpeed * 0.65f) + (calculatedSpeed * 0.35f)
            rawGpsSpeed > 0.2f -> rawGpsSpeed
            calculatedSpeed > 0.2f -> calculatedSpeed
            else -> 0f
        }

        if (previous != null && seconds >= 0.5f && seconds <= 10f &&
            previous.distanceTo(location) in 0.5f..100f && speed <= 35f
        ) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val activeSeconds = prefs.getLong(KEY_ACTIVE_SECONDS, 0L) + seconds.toLong()
            val distance = prefs.getFloat(KEY_DISTANCE_METERS, 0f) + previous.distanceTo(location)
            prefs.edit().putLong(KEY_ACTIVE_SECONDS, activeSeconds)
                .putFloat(KEY_DISTANCE_METERS, distance).apply()
            activeMinutesToday = (activeSeconds / 60L).toInt()
            distanceMetersToday = distance
        }

        lastLocation = Location(location)
        lastSpeedTimeMillis = now
        lastElapsedNanos = location.elapsedRealtimeNanos
        lastUpdateElapsed = SystemClock.elapsedRealtime()

        speed = speed.coerceIn(0f, 35f)

        if (speed < 0.4f) {
            smoothedSpeedKmh *= 0.55f
            if (smoothedSpeedKmh < 0.15f) smoothedSpeedKmh = 0f
        } else {
            val jump = abs(speed - smoothedSpeedKmh)
            val factor = when {
                smoothedSpeedKmh == 0f -> 1f
                jump > 12f -> 0.20f
                jump > 6f -> 0.35f
                else -> 0.55f
            }
            smoothedSpeedKmh += (speed - smoothedSpeedKmh) * factor
        }

        currentSpeedKmh = smoothedSpeedKmh.coerceIn(0f, 35f)

        if (currentSpeedKmh >= 0.5f) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val date = today()

            if (prefs.getString(KEY_DATE, null) != date) {
                archiveCurrentDay(context, prefs)
                reset(context)
            }

            val samples = prefs.getLong(KEY_SAMPLES, 0L) + 1L
            val total = prefs.getFloat(KEY_TOTAL, 0f) + currentSpeedKmh
            val oldMin = prefs.getFloat(KEY_MIN, Float.MAX_VALUE)
            val min = minOf(oldMin, currentSpeedKmh)
            val max = maxOf(prefs.getFloat(KEY_MAX, 0f), currentSpeedKmh)

            prefs.edit()
                .putString(KEY_DATE, date)
                .putLong(KEY_SAMPLES, samples)
                .putFloat(KEY_TOTAL, total)
                .putFloat(KEY_MIN, min)
                .putFloat(KEY_MAX, max)
                .apply()

            averageSpeedKmh = total / samples
            minimumSpeedKmh = min
            maximumSpeedKmh = max
        }
    }

    private fun archiveCurrentDay(context: Context, prefs: android.content.SharedPreferences) {
        val oldDate = prefs.getString(KEY_DATE, null) ?: return
        val samples = prefs.getLong(KEY_SAMPLES, 0L)
        if (samples <= 0L) return
        val total = prefs.getFloat(KEY_TOTAL, 0f)
        val average = total / samples
        val maximum = prefs.getFloat(KEY_MAX, 0f)
        ir.ghadmino.stepcounter.stats.SpeedHistoryRepository.save(context, oldDate, average, maximum)
    }

    private fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_DATE, null) != today()) {
            reset(context)
            return
        }

        val samples = prefs.getLong(KEY_SAMPLES, 0L)
        val total = prefs.getFloat(KEY_TOTAL, 0f)

        averageSpeedKmh = if (samples > 0) total / samples else 0f
        minimumSpeedKmh = if (samples > 0) prefs.getFloat(KEY_MIN, 0f) else 0f
        maximumSpeedKmh = if (samples > 0) prefs.getFloat(KEY_MAX, 0f) else 0f
        activeMinutesToday = (prefs.getLong(KEY_ACTIVE_SECONDS, 0L) / 60L).toInt()
        distanceMetersToday = prefs.getFloat(KEY_DISTANCE_METERS, 0f)
    }

    fun stop(context: Context) {
        try {
            currentListener?.let { listener ->
                locationManager?.removeUpdates(listener)
            }
        } catch (_: SecurityException) {
        }
        currentListener = null
        locationManager = null
        started = false
        lastLocation = null
        lastSpeedTimeMillis = 0L
        lastElapsedNanos = 0L
        lastUpdateElapsed = 0L
        smoothedSpeedKmh = 0f
        currentSpeedKmh = 0f
    }

    fun reset(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_DATE, today())
            .putLong(KEY_SAMPLES, 0L)
            .putFloat(KEY_TOTAL, 0f)
            .putFloat(KEY_MIN, 0f)
            .putFloat(KEY_MAX, 0f)
            .putLong(KEY_ACTIVE_SECONDS, 0L)
            .putFloat(KEY_DISTANCE_METERS, 0f)
            .apply()

        currentSpeedKmh = 0f
        averageSpeedKmh = 0f
        minimumSpeedKmh = 0f
        maximumSpeedKmh = 0f
        activeMinutesToday = 0
        distanceMetersToday = 0f
        lastLocation = null
        lastSpeedTimeMillis = 0L
        lastElapsedNanos = 0L
        lastUpdateElapsed = 0L
        smoothedSpeedKmh = 0f
    }

    private fun today(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
}
