package ir.ghadmino.stepcounter.pro

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.ghadmino.stepcounter.profile.ProfileRepository
import ir.ghadmino.stepcounter.step.StepHistory
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * Ghadmino Pro Tools (v1.0.3) — additive only, on top of Ali's new 1.0.2.
 * Everything is free and on-device: no paid API, no new permission.
 * Water intake, BMI/TDEE, sleep log, tap heart-rate, pace/cadence planner,
 * smart goal, breathing + stretching, barometer altitude/floors, share card.
 * Ads are untouched here (Adivery first, rewarded Adivery only, as before).
 */

private fun fa(value: Any): String {
    val digits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
    return value.toString().map { c -> if (c in '0'..'9') digits[c - '0'] else c }
        .joinToString("")
}

private fun faNum(value: Int): String =
    fa(String.format(Locale.US, "%,d", value))

private fun faDec(value: Double, digits: Int = 1): String =
    fa(String.format(Locale.US, "%.${digits}f", value))

private fun dateKey(offsetDays: Int = 0): String {
    val c = Calendar.getInstance()
    c.add(Calendar.DAY_OF_YEAR, -offsetDays)
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
}

/** Gregorian -> Jalali (Persian) date, pure arithmetic, no library. */
private fun jalaliToday(): String {
    val cal = Calendar.getInstance()
    var gy = cal.get(Calendar.YEAR)
    val gm = cal.get(Calendar.MONTH) + 1
    val gd = cal.get(Calendar.DAY_OF_MONTH)
    val gDays = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
    var jy: Int
    if (gy > 1600) { jy = 979; gy -= 1600 } else { jy = 0; gy -= 621 }
    val gy2 = if (gm > 2) gy + 1 else gy
    var days = 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 -
        80 + gd + gDays[gm - 1]
    jy += 33 * (days / 12053)
    days %= 12053
    jy += 4 * (days / 1461)
    days %= 1461
    if (days > 365) {
        jy += (days - 1) / 365
        days = (days - 1) % 365
    }
    val jm: Int
    val jd: Int
    if (days < 186) {
        jm = 1 + days / 31
        jd = 1 + days % 31
    } else {
        jm = 7 + (days - 186) / 30
        jd = 1 + (days - 186) % 30
    }
    val months = listOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    )
    val weekDays = listOf(
        "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنجشنبه", "جمعه", "شنبه"
    )
    val wd = weekDays[(cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
    return "$wd، ${fa(jd)} ${months[(jm - 1).coerceIn(0, 11)]} ${fa(jy)}"
}

@Composable
fun ProToolsScreen(onGoalApplied: (Int) -> Unit = {}) {
    val context = LocalContext.current
    val profile = remember { ProfileRepository.load(context) }
    var section by remember { mutableStateOf(0) }
    val todaySteps = remember { StepHistory.get(context, dateKey()) }
    val streak = remember { StepHistory.currentStreak(context, profile.dailyGoal) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .navigationBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ---------- Beautiful gradient header ----------
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 14.dp)
        ) {
            Box(
                Modifier.fillMaxWidth().background(
                    Brush.linearGradient(
                        listOf(Color(0xFF0F766E), Color(0xFF0284C7), Color(0xFF7C3AED))
                    )
                ).padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "✨ ابزارهای حرفه‌ای قدمینو",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(jalaliToday(), color = Color.White.copy(alpha = 0.92f))
                    Text(
                        "امروز ${faNum(todaySteps)} قدم" +
                            if (streak > 0) "  •  🔥 ${fa(streak)} روز پیاپی به هدف رسیدی" else "",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "همه رایگان و روی خود گوشی؛ بدون اینترنت و بدون هزینه.",
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // ---------- Section tabs ----------
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val tabs = listOf("❤️ سلامت", "🏃 تمرین", "🧘 آرامش", "🌍 محیط")
            tabs.forEachIndexed { index, title ->
                if (section == index) {
                    Button(
                        onClick = { section = index },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    ) { Text(title, maxLines = 1) }
                } else {
                    OutlinedButton(
                        onClick = { section = index },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    ) { Text(title, maxLines = 1) }
                }
            }
        }

        when (section) {
            0 -> {
                WaterCard()
                BmiTdeeCard()
                SleepCard()
                HeartRateCard()
            }
            1 -> {
                PaceCadenceCard()
                SmartGoalCard(onGoalApplied)
                StepsConverterCard()
            }
            2 -> {
                BreathingCard()
                StretchCard()
            }
            else -> {
                AltitudeCard()
                ShareCard()
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun ProCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        )
    ) {
        Column(
            Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (subtitle.isNotEmpty()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            content()
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f))
        Text(value, fontWeight = FontWeight.Bold)
    }
}

// ======================= 💧 Water =======================

@Composable
private fun WaterCard() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ghadmino_pro", Context.MODE_PRIVATE) }
    val profile = remember { ProfileRepository.load(context) }
    val goalMl = (profile.weightKg * 35f).roundToInt().coerceIn(1500, 4000)
    var todayMl by remember { mutableStateOf(prefs.getInt("water_" + dateKey(), 0)) }

    fun setWater(ml: Int) {
        todayMl = ml.coerceIn(0, 8000)
        prefs.edit().putInt("water_" + dateKey(), todayMl).apply()
        if (todayMl >= goalMl) {
            Toast.makeText(context, "آفرین! هدف آب امروز کامل شد 💧🎉", Toast.LENGTH_SHORT).show()
        }
    }

    val progress = (todayMl.toFloat() / goalMl).coerceIn(0f, 1f)
    val animated by animateFloatAsState(progress, tween(700), label = "water")

    ProCard("💧 آب روزانه", "هدف بر اساس وزنت: ${faNum(goalMl)} میلی‌لیتر (حدود ${fa(goalMl / 250)} لیوان)") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(128.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 26f
                    drawArc(
                        color = Color(0xFF0284C7).copy(alpha = 0.15f),
                        startAngle = -90f, sweepAngle = 360f, useCenter = false,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(size.width - stroke, size.height - stroke),
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                    if (animated > 0f) {
                        drawArc(
                            brush = Brush.sweepGradient(
                                listOf(Color(0xFF38BDF8), Color(0xFF2563EB), Color(0xFF38BDF8))
                            ),
                            startAngle = -90f, sweepAngle = 360f * animated,
                            useCenter = false,
                            topLeft = Offset(stroke / 2, stroke / 2),
                            size = Size(size.width - stroke, size.height - stroke),
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("💧", style = MaterialTheme.typography.titleLarge)
                    Text("${fa((progress * 100).roundToInt())}٪", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "${faNum(todayMl)} از ${faNum(goalMl)} میلی‌لیتر",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (todayMl >= goalMl) "هدف امروز کامل شد؛ عالیه! 🎉"
                    else "${faNum(goalMl - todayMl)} میلی‌لیتر تا هدف مونده"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { setWater(todayMl + 250) }) { Text("+ لیوان") }
                    OutlinedButton(onClick = { setWater(todayMl + 500) }) { Text("+ بطری") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { setWater(todayMl - 250) }) { Text("− لیوان") }
                    OutlinedButton(onClick = { setWater(0) }) { Text("از اول") }
                }
            }
        }
        // Last 7 days mini bars
        Text("۷ روز اخیر", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
        val week = (6 downTo 0).map { prefs.getInt("water_" + dateKey(it), 0) }
        val maxWeek = max(goalMl, week.maxOrNull() ?: 1)
        Row(
            Modifier.fillMaxWidth().height(64.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            week.forEachIndexed { index, ml ->
                val h = (ml.toFloat() / maxWeek).coerceIn(0.04f, 1f)
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Box(
                        Modifier.fillMaxWidth().height((44 * h).dp)
                            .background(
                                if (index == 6) Color(0xFF0284C7) else Color(0xFF7DD3FC),
                                RoundedCornerShape(6.dp)
                            )
                    )
                    Text(
                        listOf("۶", "۵", "۴", "۳", "۲", "۱", "امروز")[index],
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

// ======================= ⚖️ BMI + TDEE =======================

@Composable
private fun BmiTdeeCard() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ghadmino_pro", Context.MODE_PRIVATE) }
    val profile = remember { ProfileRepository.load(context) }
    var isMale by remember { mutableStateOf(prefs.getBoolean("is_male", true)) }
    var activityIndex by remember { mutableStateOf(prefs.getInt("activity_index", 1)) }

    val bmi = profile.bmi.toDouble()
    val category = when {
        bmi < 18.5 -> "کم‌وزن"
        bmi < 25.0 -> "وزن سالم ✅"
        bmi < 30.0 -> "اضافه‌وزن"
        else -> "چاقی"
    }
    val heightM = profile.heightCm / 100.0
    val healthyLow = 18.5 * heightM * heightM
    val healthyHigh = 24.9 * heightM * heightM
    val bmr = 10 * profile.weightKg + 6.25 * profile.heightCm - 5 * profile.age +
        if (isMale) 5 else -161
    val factors = listOf(1.2, 1.375, 1.55, 1.725)
    val factorLabels = listOf("کم‌تحرک", "سبک", "متوسط", "فعال")
    val tdee = bmr * factors[activityIndex.coerceIn(0, 3)]

    ProCard(
        "⚖️ شاخص توده بدنی و کالری روزانه",
        "بر اساس قد، وزن و سن پروفایلت؛ برای راهنمایی کلی است، نه تشخیص پزشکی."
    ) {
        MetricRow("شاخص توده بدنی (BMI)", "${faDec(bmi)} — $category")
        LinearProgressIndicator(
            progress = ((bmi - 14.0) / 26.0).toFloat().coerceIn(0f, 1f),
            modifier = Modifier.fillMaxWidth().height(10.dp)
        )
        MetricRow(
            "محدوده وزن سالم برای قد تو",
            "${faDec(healthyLow)} تا ${faDec(healthyHigh)} کیلوگرم"
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isMale) {
                Button(onClick = {}) { Text("آقا") }
                OutlinedButton(onClick = {
                    isMale = false; prefs.edit().putBoolean("is_male", false).apply()
                }) { Text("خانم") }
            } else {
                OutlinedButton(onClick = {
                    isMale = true; prefs.edit().putBoolean("is_male", true).apply()
                }) { Text("آقا") }
                Button(onClick = {}) { Text("خانم") }
            }
        }
        Text("میزان فعالیت روزانه:", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            factorLabels.forEachIndexed { index, label ->
                if (activityIndex == index) {
                    Button(
                        onClick = {},
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text(label, maxLines = 1) }
                } else {
                    OutlinedButton(
                        onClick = {
                            activityIndex = index
                            prefs.edit().putInt("activity_index", index).apply()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text(label, maxLines = 1) }
                }
            }
        }
        MetricRow("کالری پایه بدن (BMR)", "${faNum(bmr.roundToInt())} کالری")
        MetricRow("کالری حفظ وزن (TDEE)", "${faNum(tdee.roundToInt())} کالری")
        MetricRow("برای کاهش وزن ملایم", "${faNum((tdee - 500).roundToInt())} کالری")
        MetricRow("برای افزایش وزن ملایم", "${faNum((tdee + 300).roundToInt())} کالری")
    }
}

// ======================= 😴 Sleep =======================

@Composable
private fun SleepCard() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ghadmino_pro", Context.MODE_PRIVATE) }
    val profile = remember { ProfileRepository.load(context) }
    var hours by remember {
        mutableStateOf(prefs.getFloat("sleep_hours_" + dateKey(), 7.5f))
    }
    var quality by remember { mutableStateOf(prefs.getInt("sleep_q_" + dateKey(), 3)) }
    var savedTick by remember { mutableStateOf(0) }

    val week = remember(savedTick) {
        (0..6).map { prefs.getFloat("sleep_hours_" + dateKey(it), 0f) }.filter { it > 0f }
    }
    val avg = if (week.isEmpty()) 0.0 else week.average()
    val recommended = when {
        profile.age < 18 -> "۸ تا ۱۰ ساعت"
        profile.age >= 65 -> "۷ تا ۸ ساعت"
        else -> "۷ تا ۹ ساعت"
    }

    ProCard("😴 خواب دیشب", "خواب خوب، قدم‌های فردا را بهتر می‌کند. توصیه سن تو: $recommended") {
        Text(
            "مدت خواب: ${faDec(hours.toDouble())} ساعت",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Slider(
            value = hours,
            onValueChange = { hours = it },
            valueRange = 3f..12f,
            steps = 17
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("کیفیت خواب: ", fontWeight = FontWeight.Bold)
            (1..5).forEach { star ->
                OutlinedButton(
                    onClick = { quality = star },
                    shape = RoundedCornerShape(12.dp)
                ) { Text(if (star <= quality) "⭐" else "☆") }
            }
        }
        Button(
            onClick = {
                prefs.edit()
                    .putFloat("sleep_hours_" + dateKey(), hours)
                    .putInt("sleep_q_" + dateKey(), quality)
                    .apply()
                savedTick++
                Toast.makeText(context, "خواب دیشب ثبت شد 😴", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) { Text("ثبت خواب") }
        if (avg > 0) {
            MetricRow("میانگین خواب ۷ روز اخیر", "${faDec(avg)} ساعت")
            Text(
                when {
                    avg < 6.5 -> "خوابت کمه؛ امشب زودتر بخواب تا انرژی قدم‌هات برگرده 🌙"
                    avg <= 9.0 -> "میانگین خوابت خوبه؛ همین ریتم را نگه دار ✅"
                    else -> "زیاد خوابیدن هم خستگی می‌آورد؛ ریتم ثابت بهتره ⏰"
                }
            )
        }
    }
}

// ======================= ❤️ Heart rate (tap) =======================

@Composable
private fun HeartRateCard() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ghadmino_pro", Context.MODE_PRIVATE) }
    val profile = remember { ProfileRepository.load(context) }
    var taps by remember { mutableStateOf(0) }
    var secondsLeft by remember { mutableStateOf(15) }
    var running by remember { mutableStateOf(false) }
    var bpm by remember { mutableStateOf(prefs.getInt("last_bpm", 0)) }

    LaunchedEffect(running) {
        if (running) {
            while (secondsLeft > 0) {
                delay(1000)
                secondsLeft -= 1
            }
            running = false
            bpm = taps * 4
            if (bpm > 0) prefs.edit().putInt("last_bpm", bpm).apply()
        }
    }

    val maxHr = 220 - profile.age
    ProCard(
        "❤️ ضربان قلب دستی",
        "نبض مچ یا گردنت را بگیر؛ با هر ضربان روی دکمه بزن. ۱۵ ثانیه شمرده می‌شود."
    ) {
        if (running) {
            Text(
                "⏱ ${fa(secondsLeft)} ثانیه مانده — ضربان‌ها: ${fa(taps)}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Button(
                onClick = { taps++ },
                modifier = Modifier.fillMaxWidth().height(84.dp),
                shape = RoundedCornerShape(24.dp)
            ) { Text("❤️ ضربان", style = MaterialTheme.typography.headlineSmall) }
        } else {
            Button(
                onClick = { taps = 0; secondsLeft = 15; running = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) { Text("شروع اندازه‌گیری ۱۵ ثانیه‌ای") }
        }
        if (bpm > 0 && !running) {
            val zone = when {
                bpm < 60 -> "پایین (اگر ورزشکاری طبیعی است)"
                bpm <= 100 -> "محدوده استراحت سالم ✅"
                bpm <= (maxHr * 0.7).roundToInt() -> "منطقه چربی‌سوزی 🔥"
                bpm <= (maxHr * 0.85).roundToInt() -> "منطقه هوازی 🏃"
                else -> "شدت بالا؛ مراقب باش ⚠️"
            }
            MetricRow("آخرین ضربان تو", "${fa(bpm)} در دقیقه — $zone")
        }
        MetricRow("حداکثر ضربان تقریبی سن تو", "${fa(maxHr)} در دقیقه")
        MetricRow(
            "منطقه چربی‌سوزی",
            "${fa((maxHr * 0.6).roundToInt())} تا ${fa((maxHr * 0.7).roundToInt())}"
        )
        MetricRow(
            "منطقه هوازی",
            "${fa((maxHr * 0.7).roundToInt())} تا ${fa((maxHr * 0.85).roundToInt())}"
        )
    }
}

// ======================= 🏃 Pace & cadence =======================

@Composable
private fun PaceCadenceCard() {
    val context = LocalContext.current
    val profile = remember { ProfileRepository.load(context) }
    var distanceKm by remember { mutableStateOf(5f) }
    var minutes by remember { mutableStateOf(60f) }

    val paceMinPerKm = if (distanceKm > 0f) minutes / distanceKm else 0f
    val paceMin = paceMinPerKm.toInt()
    val paceSec = ((paceMinPerKm - paceMin) * 60).roundToInt()
    val speedKmh = if (minutes > 0f) distanceKm / (minutes / 60f) else 0f
    val stepsNeeded = (distanceKm * 100000f / max(30, profile.strideCm)).roundToInt()
    val cadence = if (minutes > 0f) (stepsNeeded / minutes).roundToInt() else 0
    val calories = profile.weightKg * distanceKm * 1.036f
    val intensity = when {
        speedKmh < 3.5f -> "آرام 🚶"
        speedKmh < 5.0f -> "متوسط"
        speedKmh < 6.5f -> "تند و چربی‌سوز 🔥"
        else -> "خیلی تند 🏃"
    }

    ProCard(
        "🏃 برنامه‌ریز سرعت، پیس و کادنس",
        "مسافت و زمان را انتخاب کن؛ قدم لازم با طول گام پروفایلت حساب می‌شود."
    ) {
        Text("مسافت: ${faDec(distanceKm.toDouble())} کیلومتر", fontWeight = FontWeight.Bold)
        Slider(
            value = distanceKm,
            onValueChange = { distanceKm = it },
            valueRange = 0.5f..20f,
            steps = 38
        )
        Text("زمان: ${fa(minutes.roundToInt())} دقیقه", fontWeight = FontWeight.Bold)
        Slider(
            value = minutes,
            onValueChange = { minutes = it },
            valueRange = 5f..240f,
            steps = 46
        )
        MetricRow("سرعت میانگین", "${faDec(speedKmh.toDouble())} کیلومتر بر ساعت — $intensity")
        MetricRow("پیس", "${fa(paceMin)}:${fa(String.format(Locale.US, "%02d", paceSec))} دقیقه بر کیلومتر")
        MetricRow("قدم لازم تقریبی", "${faNum(stepsNeeded)} قدم")
        MetricRow("کادنس (قدم در دقیقه)", fa(cadence))
        MetricRow("کالری تقریبی", "${faNum(calories.roundToInt())} کالری")
        Text(
            when {
                cadence < 90 -> "کادنس آرام است؛ برای چربی‌سوزی به ۱۰۰ تا ۱۲۰ قدم در دقیقه برس."
                cadence <= 130 -> "کادنست در محدوده عالی پیاده‌روی تند است ✅"
                else -> "کادنس خیلی بالاست؛ قدم‌ها را کمی بلندتر و آرام‌تر کن."
            }
        )
    }
}

// ======================= 🎯 Smart goal =======================

@Composable
private fun SmartGoalCard(onGoalApplied: (Int) -> Unit) {
    val context = LocalContext.current
    val profile = remember { ProfileRepository.load(context) }
    var appliedGoal by remember { mutableStateOf<Int?>(null) }

    val last7 = remember { StepHistory.recent(context, 7).map { it.second } }
    val last28 = remember { StepHistory.recent(context, 28).map { it.second } }
    val active7 = last7.filter { it > 0 }
    val avg7 = if (active7.isEmpty()) 0 else active7.average().roundToInt()
    val avg28 = last28.filter { it > 0 }.let {
        if (it.isEmpty()) 0 else it.average().roundToInt()
    }
    val best7 = last7.maxOrNull() ?: 0
    val suggested = when {
        avg7 <= 0 -> profile.dailyGoal
        avg7 < profile.dailyGoal -> ((avg7 * 1.10) / 100).roundToInt() * 100
        else -> ((avg7 * 1.05) / 100).roundToInt() * 100
    }.coerceIn(2000, 30000)

    ProCard(
        "🎯 هدف هوشمند قدم",
        "بر اساس قدم‌های واقعی ۷ و ۲۸ روز اخیرت؛ نه حدس و نه عدد ثابت."
    ) {
        MetricRow("هدف فعلی روزانه", "${faNum(profile.dailyGoal)} قدم")
        MetricRow("میانگین ۷ روز اخیر", "${faNum(avg7)} قدم")
        MetricRow("میانگین ۲۸ روز اخیر", "${faNum(avg28)} قدم")
        MetricRow("بهترین روز هفته اخیر", "${faNum(best7)} قدم")
        MetricRow("هدف پیشنهادی قدمینو", "${faNum(suggested)} قدم")
        Text(
            when {
                avg7 <= 0 -> "هنوز داده کافی نیست؛ چند روز راه برو تا پیشنهاد دقیق شود."
                suggested > profile.dailyGoal ->
                    "عملکردت از هدفت جلوتره؛ یک پله بالاتر برو 💪"
                suggested < profile.dailyGoal ->
                    "هدف فعلی شاید سنگین است؛ هدف واقع‌بینانه استمرار می‌آورد 🌱"
                else -> "هدفت دقیقاً با عملکردت جور است؛ همین را نگه دار ✅"
            }
        )
        Button(
            onClick = {
                val current = ProfileRepository.load(context)
                ProfileRepository.save(context, current.copy(dailyGoal = suggested))
                context.getSharedPreferences("ghadmino_ui", Context.MODE_PRIVATE)
                    .edit().putInt("daily_goal", suggested).apply()
                appliedGoal = suggested
                onGoalApplied(suggested)
                Toast.makeText(
                    context,
                    "هدف روزانه ${faNum(suggested)} قدم شد 🎯",
                    Toast.LENGTH_LONG
                ).show()
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(
                if (appliedGoal == suggested) "✓ هدف پیشنهادی اعمال شد"
                else "اعمال هدف پیشنهادی"
            )
        }
    }
}

// ======================= 🔁 Steps converter =======================

@Composable
private fun StepsConverterCard() {
    val context = LocalContext.current
    val profile = remember { ProfileRepository.load(context) }
    var steps by remember { mutableStateOf(8000f) }
    val km = steps * profile.strideCm / 100000f
    val minutesAt100 = steps / 100f
    val calories = profile.weightKg * km * 1.036f
    // Fun equivalents, clearly approximate.
    val footballFields = km * 1000f / 105f
    val eiffelHeights = km * 1000f / 330f

    ProCard(
        "🔁 تبدیل قدم به مسافت و کالری",
        "با طول گام ${fa(profile.strideCm)} سانتی‌متری پروفایلت."
    ) {
        Text("${faNum(steps.roundToInt())} قدم", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Slider(
            value = steps,
            onValueChange = { steps = it },
            valueRange = 500f..30000f,
            steps = 58
        )
        MetricRow("مسافت", "${faDec(km.toDouble(), 2)} کیلومتر")
        MetricRow("زمان تقریبی با سرعت معمولی", "${fa(minutesAt100.roundToInt())} دقیقه")
        MetricRow("کالری تقریبی", "${faNum(calories.roundToInt())} کالری")
        MetricRow("معادل زمین فوتبال", "${faDec(footballFields.toDouble())} زمین ⚽")
        MetricRow("معادل ارتفاع برج ایفل", "${faDec(eiffelHeights.toDouble())} بار 🗼")
    }
}

// ======================= 🧘 Breathing =======================

@Composable
private fun BreathingCard() {
    val haptic = LocalHapticFeedback.current
    // pattern: list of (label, seconds); inhale grows, exhale shrinks.
    val patterns = listOf(
        Triple("آرامش ۴-۴-۶", listOf("دم" to 4, "نگه‌دار" to 4, "بازدم" to 6), "برای کم کردن استرس روزانه"),
        Triple("جعبه‌ای ۴-۴-۴-۴", listOf("دم" to 4, "نگه‌دار" to 4, "بازدم" to 4, "نگه‌دار" to 4), "برای تمرکز قبل از کار یا تمرین"),
        Triple("خواب ۴-۷-۸", listOf("دم" to 4, "نگه‌دار" to 7, "بازدم" to 8), "برای آرام شدن قبل از خواب")
    )
    var patternIndex by remember { mutableStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var phaseIndex by remember { mutableStateOf(0) }
    var phaseElapsed by remember { mutableStateOf(0f) }
    var cycles by remember { mutableStateOf(0) }

    val phases = patterns[patternIndex].second
    val safePhase = phaseIndex.coerceIn(0, phases.lastIndex)
    val phaseLabel = phases[safePhase].first
    val phaseSeconds = phases[safePhase].second.toFloat()
    val phaseProgress = (phaseElapsed / phaseSeconds).coerceIn(0f, 1f)
    val scale = when (phaseLabel) {
        "دم" -> 0.72f + 0.28f * phaseProgress
        "بازدم" -> 1.0f - 0.28f * phaseProgress
        else -> if (safePhase == 1) 1.0f else 0.72f
    }

    LaunchedEffect(running, patternIndex) {
        if (!running) return@LaunchedEffect
        while (running) {
            delay(100)
            val currentPhases = patterns[patternIndex].second
            val idx = phaseIndex.coerceIn(0, currentPhases.lastIndex)
            phaseElapsed += 0.1f
            if (phaseElapsed >= currentPhases[idx].second) {
                phaseElapsed = 0f
                if (idx >= currentPhases.lastIndex) {
                    phaseIndex = 0
                    cycles += 1
                } else {
                    phaseIndex = idx + 1
                }
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }

    ProCard("🧘 تنفس آرامش‌بخش", patterns[patternIndex].third) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            patterns.forEachIndexed { index, pattern ->
                if (patternIndex == index) {
                    Button(
                        onClick = {},
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text(pattern.first, maxLines = 1) }
                } else {
                    OutlinedButton(
                        onClick = {
                            patternIndex = index
                            running = false
                            phaseIndex = 0
                            phaseElapsed = 0f
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text(pattern.first, maxLines = 1) }
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().height(190.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.size(150.dp)
                    .graphicsLayer(scaleX = scale, scaleY = scale)
                    .background(
                        Brush.radialGradient(
                            listOf(Color(0xFF5EEAD4), Color(0xFF0D9488), Color(0xFF0369A1))
                        ),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (running) phaseLabel else "آماده‌ای؟",
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (running) {
                        Text(
                            fa(max(1, (phaseSeconds - phaseElapsed).roundToInt())),
                            color = Color.White
                        )
                    }
                }
            }
        }
        MetricRow("چرخه کامل", fa(cycles))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { running = !running },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp)
            ) { Text(if (running) "⏸ توقف" else "▶ شروع تنفس") }
            OutlinedButton(
                onClick = {
                    running = false; phaseIndex = 0; phaseElapsed = 0f; cycles = 0
                },
                shape = RoundedCornerShape(16.dp)
            ) { Text("از اول") }
        }
    }
}

// ======================= 🤸 Stretching =======================

@Composable
private fun StretchCard() {
    val stretches = listOf(
        "🦵 کشش ساق پا" to "پاشنه روی زمین، ۳۰ ثانیه هر پا",
        "🦿 کشش ران جلو" to "پاشنه را به باسن نزدیک کن، ۳۰ ثانیه هر پا",
        "🍑 کشش باسن و لگن" to "زانو را به سمت سینه بکش، ۳۰ ثانیه هر سمت",
        "🦶 چرخش مچ پا" to "۱۰ چرخش آرام در هر جهت، هر پا",
        "🧍 کشش کمر و پهلو" to "دست‌ها بالا و خم شدن آرام به هر سمت، ۲۰ ثانیه",
        "💪 کشش شانه و گردن" to "چرخش آرام شانه‌ها و گردن، بدون فشار"
    )
    var done by remember { mutableStateOf(setOf<Int>()) }

    ProCard(
        "🤸 کشش بعد از پیاده‌روی",
        "بعد از راه رفتن طولانی، این ۶ حرکت ساده از گرفتگی عضله جلوگیری می‌کند."
    ) {
        LinearProgressIndicator(
            progress = done.size.toFloat() / stretches.size,
            modifier = Modifier.fillMaxWidth().height(10.dp)
        )
        Text(
            if (done.size == stretches.size) "همه کشش‌ها کامل شد؛ بدنت ممنونه! 🎉"
            else "${fa(done.size)} از ${fa(stretches.size)} حرکت انجام شده"
        )
        stretches.forEachIndexed { index, item ->
            val isDone = index in done
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        (if (isDone) "✅ " else "") + item.first,
                        fontWeight = FontWeight.Bold
                    )
                    Text(item.second, style = MaterialTheme.typography.bodySmall)
                }
                if (isDone) {
                    OutlinedButton(onClick = { done = done - index }) { Text("برگردان") }
                } else {
                    Button(onClick = { done = done + index }) { Text("انجام شد") }
                }
            }
        }
        OutlinedButton(
            onClick = { done = emptySet() },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) { Text("شروع دوباره کشش‌ها") }
    }
}

// ======================= 🌍 Altitude & floors =======================

@Composable
private fun AltitudeCard() {
    val context = LocalContext.current
    var pressure by remember { mutableStateOf<Float?>(null) }
    var baselineAltitude by remember { mutableStateOf<Float?>(null) }
    var sensorAvailable by remember { mutableStateOf(true) }

    DisposableEffect(context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_PRESSURE)
        if (manager == null || sensor == null) {
            sensorAvailable = false
            onDispose { }
        } else {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    if (event.values.isNotEmpty()) pressure = event.values[0]
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            onDispose { manager.unregisterListener(listener) }
        }
    }

    val altitude = pressure?.let {
        SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, it)
    }

    ProCard(
        "🏔️ ارتفاع‌سنج و طبقات",
        "با فشارسنج گوشی؛ بدون GPS و بدون اینترنت. همه گوشی‌ها این حسگر را ندارند."
    ) {
        when {
            !sensorAvailable -> Text("⚠ فشارسنج روی این گوشی پیدا نشد؛ بقیه ابزارها همچنان کار می‌کنند.")
            altitude == null -> Text("در حال خواندن فشار هوا… چند ثانیه صبر کن.")
            else -> {
                MetricRow("فشار هوا", "${faDec((pressure ?: 0f).toDouble())} هکتوپاسکال")
                MetricRow("ارتفاع تقریبی از سطح دریا", "${faNum(altitude.roundToInt())} متر")
                val base = baselineAltitude
                if (base == null) {
                    Text("قبل از بالا رفتن از پله یا کوه، نقطه شروع را ثبت کن.")
                } else {
                    val delta = altitude - base
                    MetricRow("تغییر ارتفاع از نقطه شروع", "${faDec(delta.toDouble())} متر")
                    MetricRow(
                        "معادل طبقه (هر طبقه ۳ متر)",
                        faDec(abs(delta) / 3.0)
                    )
                    Text(
                        when {
                            delta >= 3f -> "آفرین، داری بالا می‌روی! 🧗"
                            delta <= -3f -> "در حال پایین آمدنی؛ زانوها را مراقبت کن 🦵"
                            else -> "تقریباً هم‌سطح نقطه شروعی."
                        }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { baselineAltitude = altitude },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    ) { Text("ثبت نقطه شروع") }
                    OutlinedButton(
                        onClick = { baselineAltitude = null },
                        shape = RoundedCornerShape(16.dp)
                    ) { Text("پاک کردن") }
                }
            }
        }
    }
}

// ======================= 📤 Share today's card =======================

@Composable
private fun ShareCard() {
    val context = LocalContext.current
    val profile = remember { ProfileRepository.load(context) }
    val prefs = remember { context.getSharedPreferences("ghadmino_pro", Context.MODE_PRIVATE) }
    val steps = remember { StepHistory.get(context, dateKey()) }
    val streak = remember { StepHistory.currentStreak(context, profile.dailyGoal) }
    val lifetime = remember { StepHistory.totalLifetime(context) }
    val waterMl = prefs.getInt("water_" + dateKey(), 0)
    val distanceKm = steps * profile.strideCm / 100000.0
    val calories = profile.weightKg * distanceKm * 1.036
    val percent = if (profile.dailyGoal > 0) {
        (steps * 100 / profile.dailyGoal)
    } else 0

    val shareText = buildString {
        appendLine("🚶 قدمینو — گزارش امروز من")
        appendLine(jalaliToday())
        appendLine("👣 قدم: ${faNum(steps)} از ${faNum(profile.dailyGoal)} (${fa(percent)}٪ هدف)")
        appendLine("🛣️ مسافت: ${faDec(distanceKm, 2)} کیلومتر")
        appendLine("🔥 کالری تقریبی: ${faNum(calories.roundToInt())}")
        if (waterMl > 0) appendLine("💧 آب: ${faNum(waterMl)} میلی‌لیتر")
        if (streak > 0) appendLine("🔥 ${fa(streak)} روز پیاپی به هدفم رسیدم")
        appendLine("🏆 مجموع قدم‌های عمرم در قدمینو: ${faNum(lifetime)}")
    }

    ProCard("📤 کارت امروز من", "پیشرفت امروزت را با یک کلیک برای خانواده و دوست‌ها بفرست.") {
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Box(
                Modifier.fillMaxWidth().background(
                    Brush.linearGradient(
                        listOf(Color(0xFF7C3AED), Color(0xFFDB2777), Color(0xFFF59E0B))
                    )
                ).padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "🚶 ${faNum(steps)} قدم امروز",
                        color = Color.White,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${fa(percent)}٪ هدف روزانه • ${faDec(distanceKm, 2)} کیلومتر • " +
                            "${faNum(calories.roundToInt())} کالری",
                        color = Color.White
                    )
                    if (streak > 0) {
                        Text("🔥 ${fa(streak)} روز پیاپی به هدف رسیدم", color = Color.White)
                    }
                    Text(jalaliToday(), color = Color.White.copy(alpha = 0.9f))
                }
            }
        }
        Button(
            onClick = {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "گزارش امروز قدمینو")
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }
                runCatching {
                    context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری گزارش امروز"))
                }.onFailure {
                    Toast.makeText(context, "برنامه‌ای برای اشتراک‌گذاری پیدا نشد", Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) { Text("📤 اشتراک‌گذاری گزارش امروز") }
    }
}
