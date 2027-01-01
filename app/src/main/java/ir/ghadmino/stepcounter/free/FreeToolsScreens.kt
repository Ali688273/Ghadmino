package ir.ghadmino.stepcounter.free

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.location.LocationManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import ir.ghadmino.stepcounter.notification.SmartReminders
import ir.ghadmino.stepcounter.profile.ProfileRepository
import ir.ghadmino.stepcounter.speed.SpeedTracker
import ir.ghadmino.stepcounter.step.StepHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.location.LocationListener
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import java.io.File
import java.net.URL
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun faNum(value: String): String =
    value.map { if (it in '0'..'9') "۰۱۲۳۴۵۶۷۸۹"[it - '0'] else it }.joinToString("")

/** GPS speedometer — free, Android LocationManager only, no paid API. */
@Composable
fun SpeedometerScreen() {
    val context = LocalContext.current
    val tracker = remember { SpeedTracker(context) }
    var running by remember { mutableStateOf(false) }
    var current by remember { mutableFloatStateOf(0f) }
    var average by remember { mutableFloatStateOf(0f) }
    var maximum by remember { mutableFloatStateOf(0f) }
    var distanceM by remember { mutableFloatStateOf(0f) }
    var startDistance by remember { mutableFloatStateOf(0f) }
    var elapsedSec by remember { mutableLongStateOf(0L) }
    var sessionStart by remember { mutableLongStateOf(0L) }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun begin() {
        val fine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!fine) {
            Toast.makeText(
                context,
                "مجوز موقعیت دقیق نیست؛ برای سرعت‌سنج، موقعیت دقیق را اجازه بده",
                Toast.LENGTH_LONG
            ).show()
        }
        startDistance = tracker.distanceMetersToday
        sessionStart = System.currentTimeMillis()
        running = tracker.start()
        if (!running) {
            Toast.makeText(
                context,
                "موقعیت گوشی روشن نیست؛ مکان‌یابی را روشن کن و دوباره شروع کن",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) begin()
        else Toast.makeText(context, "بدون مجوز موقعیت، سرعت‌سنج کار نمی‌کند", Toast.LENGTH_LONG).show()
    }

    LaunchedEffect(running) {
        while (running) {
            current = tracker.currentSpeedKmh
            average = tracker.averageSpeedKmh
            maximum = tracker.maximumSpeedKmh
            distanceM = (tracker.distanceMetersToday - startDistance).coerceAtLeast(0f)
            elapsedSec = (System.currentTimeMillis() - sessionStart) / 1000L
            delay(500L)
        }
    }
    DisposableEffect(Unit) { onDispose { tracker.stop() } }

    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("سرعت‌سنج GPS", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("رایگان و بدون اینترنت؛ فقط با GPS گوشی", style = MaterialTheme.typography.bodyMedium)

        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(260.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 34f
                // 3D depth shadow ring
                drawArc(
                    color = Color.Black.copy(alpha = 0.18f),
                    startAngle = 135f, sweepAngle = 270f, useCenter = false,
                    topLeft = Offset(stroke / 2, stroke / 2 + 10f),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = primary.copy(alpha = 0.15f),
                    startAngle = 135f, sweepAngle = 270f, useCenter = false,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                val fraction = (current / 15f).coerceIn(0f, 1f)
                if (fraction > 0f) {
                    drawArc(
                        brush = Brush.sweepGradient(listOf(primary, tertiary, primary)),
                        startAngle = 135f, sweepAngle = 270f * fraction, useCenter = false,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(size.width - stroke, size.height - stroke),
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    faNum(String.format(Locale.US, "%.1f", current)),
                    style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.Bold
                )
                Text("کیلومتر بر ساعت", style = MaterialTheme.typography.titleMedium)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SpeedStat(Modifier.weight(1f), "میانگین", faNum(String.format(Locale.US, "%.1f", average)))
            SpeedStat(Modifier.weight(1f), "بیشترین", faNum(String.format(Locale.US, "%.1f", maximum)))
            SpeedStat(
                Modifier.weight(1f), "مسافت",
                faNum(String.format(Locale.US, "%.2f km", distanceM / 1000f))
            )
            SpeedStat(
                Modifier.weight(1f), "زمان",
                faNum(String.format(Locale.US, "%d:%02d", elapsedSec / 60, elapsedSec % 60))
            )
        }

        Button(
            onClick = {
                if (running) {
                    tracker.stop(); running = false; current = 0f
                } else if (hasPermission()) begin()
                else permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(18.dp)
        ) {
            Text(if (running) "توقف سرعت‌سنج" else "شروع سرعت‌سنج", fontWeight = FontWeight.Bold)
        }
        Text(
            "برای دقت بهتر در فضای باز راه برو. مصرف باتری کم نگه داشته شده است.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun SpeedStat(modifier: Modifier, title: String, value: String) {
    Card(
        modifier,
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            Text(value, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/** Smart local reminders: water + walk. Free, on-device alarms only. */
@Composable
fun SmartRemindersScreen() {
    val context = LocalContext.current
    var water by remember { mutableStateOf(SmartReminders.waterEnabled(context)) }
    var walk by remember { mutableStateOf(SmartReminders.walkEnabled(context)) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("یادآوری هوشمند", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("رایگان و روی خود گوشی؛ بدون سرور و هزینه.")
        ReminderToggle("💧 یادآوری آب خوردن", "هر ۲ ساعت در طول روز", water) {
            water = it; SmartReminders.setWater(context, it)
        }
        ReminderToggle("👟 یادآوری راه رفتن", "اگر مدت زیادی بی‌حرکت بمانی", walk) {
            walk = it; SmartReminders.setWalk(context, it)
        }
    }
}

@Composable
private fun ReminderToggle(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(desc, style = MaterialTheme.typography.bodyMedium)
            }
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}

/** Monthly PDF report, generated locally and shared via FileProvider. */
@Composable
fun MonthlyReportScreen() {
    val context = LocalContext.current
    val days = remember { StepHistory.recent(context, 30).reversed() }
    val total = days.sumOf { it.second }
    val best = days.maxByOrNull { it.second }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("گزارش ماهانه", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("مجموع ۳۰ روز: " + faNum(total.toString()) + " قدم", fontWeight = FontWeight.Bold)
                Text("میانگین روزانه: " + faNum((total / 30).toString()) + " قدم")
                if (best != null) Text("بهترین روز: " + faNum(best.first) + " با " + faNum(best.second.toString()) + " قدم")
            }
        }
        Button(
            onClick = { shareMonthlyPdf(context, days) },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(18.dp)
        ) { Text("ساخت و اشتراک‌گذاری PDF", fontWeight = FontWeight.Bold) }
        Text("PDF روی خود گوشی ساخته می‌شود؛ رایگان و بدون اینترنت.", style = MaterialTheme.typography.bodySmall)
    }
}

private fun shareMonthlyPdf(context: Context, days: List<Pair<String, Int>>) {
    try {
        val profile = ProfileRepository.load(context)
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas
        val titlePaint = Paint().apply { textSize = 26f; isFakeBoldText = true }
        val paint = Paint().apply { textSize = 15f }
        val barPaint = Paint().apply { color = android.graphics.Color.rgb(23, 107, 91) }
        canvas.drawText("Ghadmino - Monthly Report", 40f, 60f, titlePaint)
        canvas.drawText(
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) +
                "   " + profile.name,
            40f, 92f, paint
        )
        val total = days.sumOf { it.second }
        canvas.drawText("Total steps (30 days): $total", 40f, 124f, paint)
        canvas.drawText("Daily average: ${total / 30}", 40f, 148f, paint)
        val maxSteps = (days.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
        var y = 190f
        for ((date, steps) in days) {
            canvas.drawText(date, 40f, y, paint)
            canvas.drawText(steps.toString(), 150f, y, paint)
            val barWidth = 320f * steps / maxSteps
            canvas.drawRect(230f, y - 12f, 230f + barWidth, y + 2f, barPaint)
            y += 21f
            if (y > 800f) break
        }
        document.finishPage(page)
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "ghadmino-monthly-report.pdf")
        FileOutputStream(file).use { document.writeTo(it) }
        document.close()
        val uri = FileProvider.getUriForFile(
            context, "ir.ghadmino.stepcounter.fileprovider", file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "گزارش ماهانه قدمینو"))
    } catch (e: Exception) {
        Toast.makeText(context, "ساخت PDF ناموفق بود", Toast.LENGTH_LONG).show()
    }
}

/** Weight log + calorie estimate with a 3D bar chart. Local data only. */
@Composable
fun WeightCalorieScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ghadmino_weight", Context.MODE_PRIVATE) }
    var weightInput by remember {
        mutableStateOf(ProfileRepository.load(context).weightKg.toString())
    }
    var entries by remember { mutableStateOf(loadWeights(prefs)) }
    val profile = ProfileRepository.load(context)
    val week = remember { StepHistory.recent(context, 7).reversed() }
    // Rough local estimate: ~0.04 kcal per step scaled by body weight / 70kg.
    val calories = week.map { (_, steps) -> (steps * 0.04f * profile.weightKg / 70f).toInt() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("وزن و کالری", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = weightInput,
                onValueChange = { weightInput = it },
                label = { Text("وزن امروز (کیلوگرم)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Button(onClick = {
                val w = weightInput.toFloatOrNull()
                if (w != null && w in 20f..250f) {
                    val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    prefs.edit().putFloat("w_$today", w).apply()
                    ProfileRepository.save(context, profile.copy(weightKg = w))
                    entries = loadWeights(prefs)
                    Toast.makeText(context, "وزن ثبت شد", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "وزن معتبر وارد کن", Toast.LENGTH_SHORT).show()
                }
            }) { Text("ثبت") }
        }

        Text("نمودار وزن (سه‌بعدی)", fontWeight = FontWeight.Bold)
        if (entries.isEmpty()) {
            Text("هنوز وزنی ثبت نشده؛ امروز اولین وزن را ثبت کن.")
        } else {
            BarChart3D(entries.map { it.second }, MaterialTheme.colorScheme.primary)
            Text(
                "آخرین وزن: " + faNum(entries.last().second.toString()) + " کیلوگرم",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Text("کالری سوزانده‌شده ۷ روز اخیر (سه‌بعدی)", fontWeight = FontWeight.Bold)
        BarChart3D(calories.map { it.toFloat() }, MaterialTheme.colorScheme.tertiary)
        Text(
            "مجموع هفته: " + faNum(calories.sum().toString()) + " کالری (تقریبی)",
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

private fun loadWeights(prefs: android.content.SharedPreferences): List<Pair<String, Float>> =
    prefs.all.entries
        .filter { it.key.startsWith("w_") }
        .mapNotNull { (k, v) -> (v as? Float)?.let { k.removePrefix("w_") to it } }
        .sortedBy { it.first }
        .takeLast(14)

@Composable
private fun BarChart3D(values: List<Float>, color: Color) {
    val maxValue = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
    val minValue = (values.minOrNull() ?: 0f)
    val range = (maxValue - minValue).coerceAtLeast(1f)
    Canvas(Modifier.fillMaxWidth().height(180.dp)) {
        if (values.isEmpty()) return@Canvas
        val depth = 12f
        val slot = size.width / values.size
        val barWidth = (slot * 0.55f).coerceAtMost(56f)
        values.forEachIndexed { index, value ->
            val fraction = 0.15f + 0.85f * ((value - minValue) / range)
            val barHeight = (size.height - depth - 8f) * fraction
            val x = index * slot + (slot - barWidth) / 2f
            val top = size.height - barHeight
            // side face (3D depth)
            drawRect(
                color = color.copy(alpha = 0.45f),
                topLeft = Offset(x + depth, top - depth),
                size = Size(barWidth, barHeight)
            )
            // top face
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(x, top)
                lineTo(x + depth, top - depth)
                lineTo(x + barWidth + depth, top - depth)
                lineTo(x + barWidth, top)
                close()
            }
            drawPath(path, color = color.copy(alpha = 0.7f))
            // front face with gradient
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(color.copy(alpha = 0.75f), color)
                ),
                topLeft = Offset(x, top),
                size = Size(barWidth, barHeight)
            )
        }
    }
}

/**
 * GPS walking-route map. Free OpenStreetMap tiles, no API key, no paid
 * service, no server cost. Route is drawn locally from LocationManager.
 */
@Composable
fun GpsMapScreen() {
    val context = LocalContext.current
    var tracking by remember { mutableStateOf(false) }
    var points by remember { mutableStateOf<List<Pair<Double, Double>>>(emptyList()) }
    var distanceM by remember { mutableFloatStateOf(0f) }
    var zoom by remember { mutableIntStateOf(16) }
    var tiles by remember { mutableStateOf<Map<Pair<Int, Int>, Bitmap>>(emptyMap()) }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    val listener = remember {
        object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val point = location.latitude to location.longitude
                val last = points.lastOrNull()
                if (last == null) {
                    points = listOf(point)
                } else {
                    val d = haversineMeters(last, point)
                    if (d >= 3.0) {
                        distanceM += d.toFloat()
                        points = points + point
                    }
                }
            }
        }
    }

    fun begin() {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (!runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) {
            Toast.makeText(context, "GPS گوشی خاموش است؛ روشنش کن", Toast.LENGTH_LONG).show()
        }
        try {
            @Suppress("MissingPermission")
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 2f, listener)
            tracking = true
        } catch (_: SecurityException) {
            Toast.makeText(context, "مجوز موقعیت داده نشده است", Toast.LENGTH_LONG).show()
        }
    }

    fun stop() {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        runCatching { lm.removeUpdates(listener) }
        tracking = false
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) begin()
        else Toast.makeText(context, "بدون مجوز موقعیت، نقشه کار نمی‌کند", Toast.LENGTH_LONG).show()
    }

    DisposableEffect(Unit) { onDispose { stop() } }

    val center = points.lastOrNull()
    // Fetch the 3x3 OpenStreetMap tiles around the current position.
    LaunchedEffect(center, zoom) {
        if (center == null) return@LaunchedEffect
        val (cx, cy) = tileXY(center.first, center.second, zoom)
        val wanted = (-1..1).flatMap { dx -> (-1..1).map { dy -> (cx + dx) to (cy + dy) } }
        val fetched = withContext(Dispatchers.IO) {
            wanted.mapNotNull { (x, y) ->
                tiles[x to y]?.let { return@mapNotNull (x to y) to it }
                runCatching {
                    val url = URL("https://tile.openstreetmap.org/$zoom/$x/$y.png")
                    val conn = url.openConnection().apply {
                        setRequestProperty("User-Agent", "Ghadmino/1.0.2 (Android)")
                        connectTimeout = 8000
                        readTimeout = 8000
                    }
                    conn.getInputStream().use { BitmapFactory.decodeStream(it) }
                }.getOrNull()?.let { (x to y) to it }
            }.toMap()
        }
        if (fetched.isNotEmpty()) tiles = tiles + fetched
    }

    val routeColor = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("نقشه GPS مسیر پیاده‌روی", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("رایگان با نقشه OpenStreetMap؛ بدون کلید و بدون هزینه", style = MaterialTheme.typography.bodyMedium)

        Card(
            Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
        ) {
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxSize()) {
                    if (center == null) return@Canvas
                    val (cx, cy) = tileXY(center.first, center.second, zoom)
                    val tileSize = (size.width / 2.2f).coerceAtLeast(128f)
                    val centerPx = worldPixel(center.first, center.second, zoom)
                    fun toScreen(lat: Double, lon: Double): Offset {
                        val p = worldPixel(lat, lon, zoom)
                        val scale = tileSize / 256f
                        return Offset(
                            size.width / 2f + ((p.first - centerPx.first) * scale).toFloat(),
                            size.height / 2f + ((p.second - centerPx.second) * scale).toFloat()
                        )
                    }
                    for (dx in -1..1) for (dy in -1..1) {
                        val bmp = tiles[(cx + dx) to (cy + dy)] ?: continue
                        val origin = toScreen(
                            tileLat(cy + dy, zoom), tileLon(cx + dx, zoom)
                        )
                        drawImage(
                            image = bmp.asImageBitmap(),
                            dstOffset = IntOffset(origin.x.toInt(), origin.y.toInt()),
                            dstSize = IntSize(tileSize.toInt() + 1, tileSize.toInt() + 1)
                        )
                    }
                    // Route line with soft shadow (3D feel)
                    val screenPoints = points.map { toScreen(it.first, it.second) }
                    for (i in 1 until screenPoints.size) {
                        drawLine(
                            color = Color.Black.copy(alpha = 0.25f),
                            start = screenPoints[i - 1] + Offset(0f, 4f),
                            end = screenPoints[i] + Offset(0f, 4f),
                            strokeWidth = 10f, cap = StrokeCap.Round
                        )
                        drawLine(
                            color = routeColor,
                            start = screenPoints[i - 1], end = screenPoints[i],
                            strokeWidth = 10f, cap = StrokeCap.Round
                        )
                    }
                    screenPoints.firstOrNull()?.let {
                        drawCircle(Color.White, radius = 12f, center = it)
                        drawCircle(routeColor, radius = 8f, center = it)
                    }
                    screenPoints.lastOrNull()?.let {
                        drawCircle(Color.White, radius = 16f, center = it)
                        drawCircle(routeColor, radius = 11f, center = it)
                    }
                }
                if (center == null) {
                    Text(
                        "شروع را بزن تا موقعیت و مسیرت روی نقشه بیاید",
                        Modifier.align(Alignment.Center).padding(24.dp),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
                Text(
                    "© OpenStreetMap",
                    Modifier.align(Alignment.BottomEnd).padding(8.dp),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SpeedStat(
                Modifier.weight(1f), "مسافت مسیر",
                faNum(String.format(Locale.US, "%.2f km", distanceM / 1000f))
            )
            SpeedStat(Modifier.weight(1f), "نقطه مسیر", faNum(points.size.toString()))
            OutlinedButton(onClick = { zoom = (zoom + 1).coerceAtMost(18) }) { Text("+") }
            OutlinedButton(onClick = { zoom = (zoom - 1).coerceAtLeast(13) }) { Text("−") }
        }

        Button(
            onClick = {
                if (tracking) stop()
                else if (hasPermission()) begin()
                else permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(18.dp)
        ) {
            Text(if (tracking) "توقف ثبت مسیر" else "شروع ثبت مسیر", fontWeight = FontWeight.Bold)
        }
        if (points.isNotEmpty() && !tracking) {
            OutlinedButton(
                onClick = { points = emptyList(); distanceM = 0f },
                modifier = Modifier.fillMaxWidth()
            ) { Text("پاک کردن مسیر") }
        }
    }
}

private fun worldPixel(lat: Double, lon: Double, zoom: Int): Pair<Double, Double> {
    val scale = 256.0 * 2.0.pow(zoom)
    val x = (lon + 180.0) / 360.0 * scale
    val latRad = lat * PI / 180.0
    val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * scale
    return x to y
}

private fun tileXY(lat: Double, lon: Double, zoom: Int): Pair<Int, Int> {
    val p = worldPixel(lat, lon, zoom)
    return floor(p.first / 256.0).toInt() to floor(p.second / 256.0).toInt()
}

private fun tileLon(x: Int, zoom: Int): Double = x / 2.0.pow(zoom) * 360.0 - 180.0

private fun tileLat(y: Int, zoom: Int): Double {
    val n = PI - 2.0 * PI * y / 2.0.pow(zoom)
    return 180.0 / PI * atan2(sinh(n), 1.0)
}

private fun sinh(x: Double): Double = (kotlin.math.exp(x) - kotlin.math.exp(-x)) / 2.0

private fun haversineMeters(a: Pair<Double, Double>, b: Pair<Double, Double>): Double {
    val r = 6371000.0
    val dLat = (b.first - a.first) * PI / 180.0
    val dLon = (b.second - a.second) * PI / 180.0
    val h = sin(dLat / 2).pow(2) +
        cos(a.first * PI / 180.0) * cos(b.first * PI / 180.0) * sin(dLon / 2).pow(2)
    return 2 * r * atan2(sqrt(h), sqrt(1 - h))
}
