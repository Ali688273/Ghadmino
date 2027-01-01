package ir.ghadmino.stepcounter

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import android.widget.Toast
import ir.ghadmino.stepcounter.free.SpeedometerScreen
import ir.ghadmino.stepcounter.free.GpsMapScreen
import ir.ghadmino.stepcounter.free.SmartRemindersScreen
import ir.ghadmino.stepcounter.free.MonthlyReportScreen
import ir.ghadmino.stepcounter.free.WeightCalorieScreen
import ir.ghadmino.stepcounter.pro.ProToolsScreen
import ir.ghadmino.stepcounter.level.LevelRepository
import androidx.compose.material3.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ir.ghadmino.stepcounter.analytics.ActivityAnalyticsRepository
import ir.ghadmino.stepcounter.analytics.ActivityIntelligenceScreen
import ir.ghadmino.stepcounter.notification.InactivityScheduler
import ir.ghadmino.stepcounter.backup.BackupScreen
import ir.ghadmino.stepcounter.insights.ActivityInsightsRepository
import ir.ghadmino.stepcounter.insights.ActivityInsightsScreen
import ir.ghadmino.stepcounter.health.HealthConnectScreen
import ir.ghadmino.stepcounter.health.HealthConnectRepository
import ir.ghadmino.stepcounter.free.StepSource
import ir.ghadmino.stepcounter.free.StepSourceRepository
import ir.ghadmino.stepcounter.workout.WorkoutScreen
import ir.ghadmino.stepcounter.plan.StepPlanScreen
import ir.ghadmino.stepcounter.activity.ManualActivityScreen
import ir.ghadmino.stepcounter.history.ActivityCalendarScreen
import ir.ghadmino.stepcounter.challenge.ChallengesScreen
import ir.ghadmino.stepcounter.settings.SettingsScreen
import ir.ghadmino.stepcounter.profile.ProfileRepository
import ir.ghadmino.stepcounter.profile.ProfileScreen
import ir.ghadmino.stepcounter.profile.ProfileExtrasScreen
import ir.ghadmino.stepcounter.achievement.AchievementsScreen
import ir.ghadmino.stepcounter.level.LevelScreen
import ir.ghadmino.stepcounter.stats.StatsRepository
import ir.ghadmino.stepcounter.stats.StatsScreen
import ir.ghadmino.stepcounter.step.StepCounterService
import ir.ghadmino.stepcounter.step.StepHistory
import ir.ghadmino.stepcounter.free.FreeFeaturesScreen
import ir.ghadmino.stepcounter.free.WeeklyReportScheduler
import ir.ghadmino.stepcounter.ui.theme.GhadminoTheme
import ir.ghadmino.stepcounter.ads.GhadminoAdsManager
import ir.ghadmino.stepcounter.ads.GhadminoBanner
import ir.ghadmino.stepcounter.ads.GhadminoNativeAdCards
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import ir.ghadmino.stepcounter.activity.ActivityTimeRepository

class MainActivity : ComponentActivity() {
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasActivityRecognitionPermission()) startStepService()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        GhadminoAdsManager.prepare(this)
        requestPermissions()
        setContent {
            var themeId by remember { mutableStateOf(getSharedPreferences("ghadmino_ui", Context.MODE_PRIVATE).getString("selected_theme", "default") ?: "default") }
            GhadminoTheme(themeId = themeId) {
                var fontScale by remember {
                    mutableFloatStateOf(
                        getSharedPreferences("ghadmino_ui", Context.MODE_PRIVATE)
                            .getFloat("font_scale", 1f)
                    )
                }
                CompositionLocalProvider(
                    LocalDensity provides Density(
                        density = LocalDensity.current.density,
                        fontScale = LocalDensity.current.fontScale * fontScale
                    )
                ) {
                    GhadminoApp(
                        onThemeChanged = { newTheme ->
                            getSharedPreferences("ghadmino_ui", Context.MODE_PRIVATE).edit().putString("selected_theme", newTheme).apply()
                            themeId = newTheme
                        },
                        onFontScaleChanged = { scale ->
                            fontScale = scale
                            getSharedPreferences("ghadmino_ui", Context.MODE_PRIVATE)
                                .edit().putFloat("font_scale", scale).apply()
                        }
                    )
                }
            }
        }
        if (hasActivityRecognitionPermission()) startStepService()
        InactivityScheduler.schedule(this)
        WeeklyReportScheduler.schedule(this)
    }


    override fun onStart() {
        super.onStart()
        GhadminoAdsManager.onAppForegrounded(this)
    }

    override fun onStop() {
        GhadminoAdsManager.onAppBackgrounded()
        super.onStop()
    }

    private fun requestPermissions() {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) permissions.add(Manifest.permission.ACTIVITY_RECOGNITION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        if (permissions.isNotEmpty()) permissionLauncher.launch(permissions.toTypedArray())
    }

    private fun hasActivityRecognitionPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    private fun startStepService() {
        if (!hasActivityRecognitionPermission()) return
        val intent = Intent(this, StepCounterService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
        } catch (_: SecurityException) {
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GhadminoApp(onThemeChanged: (String) -> Unit, onFontScaleChanged: (Float) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ghadmino_ui", Context.MODE_PRIVATE) }
    var goal by remember { mutableIntStateOf(ProfileRepository.load(context).dailyGoal) }
    var steps by remember { mutableIntStateOf(ActivityAnalyticsRepository.today(context)) }
    var stepSource by remember { mutableStateOf(StepSourceRepository.get(context)) }
    var walkingMinutes by remember { mutableIntStateOf(ActivityTimeRepository.todayActiveMinutes(context)) }
    var showInitialProfile by remember { mutableStateOf(!ProfileRepository.isComplete(context)) }
    var selectedTheme by remember { mutableStateOf(prefs.getString("selected_theme", "default") ?: "default") }
    var tab by remember { mutableIntStateOf(0) }
    var morePage by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var profileName by remember { mutableStateOf(ProfileRepository.load(context).name) }
    var insights by remember { mutableStateOf(ActivityInsightsRepository.calculate(context, goal)) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        var lastHealthRefresh = 0L
        var lastSavedSteps = steps
        var lastInsightRefresh = 0L
        while (true) {
            stepSource = StepSourceRepository.get(context)
            val phoneSteps = ActivityAnalyticsRepository.today(context)
            val now = System.currentTimeMillis()
            if (stepSource == StepSource.PHONE || (stepSource == StepSource.AUTO && StepCounterService.sensorAvailable)) {
                steps = phoneSteps
            } else if (now - lastHealthRefresh >= 60000L) {
                val hc = try { HealthConnectRepository.todaySteps(context) } catch (_: Exception) { null }
                val manualSteps = ir.ghadmino.stepcounter.activity.ManualActivityRepository.stepsForDate(
                    context,
                    java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                )
                steps = if (hc != null) {
                    (hc + manualSteps.toLong()).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                } else phoneSteps
                lastHealthRefresh = now
            }
            if (steps != lastSavedSteps) {
                StepHistory.saveToday(context, steps)
                lastSavedSteps = steps
            }
            walkingMinutes = ActivityTimeRepository.todayActiveMinutes(context)
            if (now - lastInsightRefresh >= 10000L) {
                insights = ActivityInsightsRepository.calculate(context, goal)
                lastInsightRefresh = now
            }
            delay(1000)
        }
    }

    var lastAdNavigationKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tab, morePage) {
        val navigationKey = tab.toString() + ":" + (morePage ?: "")
        if (lastAdNavigationKey != null && lastAdNavigationKey != navigationKey) {
            (context as? ComponentActivity)?.let { GhadminoAdsManager.onUserNavigation(it) }
        }
        lastAdNavigationKey = navigationKey
    }

    val progress = if (goal > 0) (steps.toFloat() / goal).coerceIn(0f, 1f) else 0f
    val profile = ProfileRepository.load(context)
    val distanceKm = steps * profile.strideCm / 100000.0
    val activeSeconds = ActivityTimeRepository.todayActiveSeconds(context)
    val distanceMeters = steps * profile.strideCm.toDouble() / 100.0
    val walkingSpeedKmh = if (activeSeconds > 0) (distanceMeters / activeSeconds * 3.6).coerceIn(1.5, 7.5) else 4.0
    val walkingSpeedMPerMin = walkingSpeedKmh * 1000.0 / 60.0
    val met = ((0.1 * walkingSpeedMPerMin + 3.5) / 3.5).coerceIn(2.0, 6.8)
    val calories = if (activeSeconds > 0) met * profile.weightKg * activeSeconds / 3600.0 else 0.0

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                title = {
                    Text("قدمینو", fontWeight = FontWeight.Bold)
                },
                actions = { }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                tonalElevation = 12.dp
            ) {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.DirectionsWalk, null) },
                    label = { Text("خانه") }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(Icons.Default.BarChart, null) },
                    label = { Text("آمار") }
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Default.Build, null) },
                    label = { Text("ابزارها") }
                )
                NavigationBarItem(
                    selected = tab == 3,
                    onClick = { tab = 3 },
                    icon = { Icon(Icons.Default.Apps, null) },
                    label = { Text("بیشتر") }
                )
                NavigationBarItem(
                    selected = tab == 4,
                    onClick = { tab = 4 },
                    icon = { Icon(Icons.Default.Settings, null) },
                    label = { Text("تنظیمات") }
                )
            }
        }
    ) { padding ->
        when (tab) {
            0 -> HomePage(
                padding = padding,
                steps = steps,
                goal = goal,
                progress = progress,
                distanceKm = distanceKm,
                calories = calories,
                walkingMinutes = walkingMinutes,
                onGoalChanged = {
                    goal = it
                    val profile = ProfileRepository.load(context)
                    ProfileRepository.save(context, profile.copy(dailyGoal = it))
                    prefs.edit().putInt("daily_goal", it).apply()
                },
                onManualActivityChanged = {
                    steps = ActivityAnalyticsRepository.today(context)
                    StepHistory.saveToday(context, steps)
                    walkingMinutes = ActivityTimeRepository.todayActiveMinutes(context) +
                        ir.ghadmino.stepcounter.activity.ManualActivityRepository.minutesForDate(
                            context,
                            java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                        )
                    insights = ActivityInsightsRepository.calculate(context, goal)
                }
            )
            1 -> StatsScreen(
                StatsRepository.load(context, goal),
                goal
            )
            2 -> ToolsPage(onOpen = { morePage = it })
            3 -> MorePage(
                profileName = profileName,
                onOpen = { morePage = it }
            )
            4 -> SettingsScreen(
                onProfile = { morePage = "profile" },
                onHistory = { morePage = "history" },
                onHealth = { morePage = "health" },
                onBackup = { morePage = "backup" },
                selectedTheme = selectedTheme,
                onThemeSelected = { id ->
                    selectedTheme = id
                    onThemeChanged(id)
                },
                fontScale = context.getSharedPreferences("ghadmino_ui", Context.MODE_PRIVATE).getFloat("font_scale", 1f),
                onFontScaleChanged = onFontScaleChanged
            )
        }
    }

    when (morePage) {
        "profile" -> FullPageDialog("پروفایل", onClose = { morePage = null }) {
            ProfileScreen {
                val updatedProfile = ProfileRepository.load(context)
                profileName = updatedProfile.name
                goal = updatedProfile.dailyGoal
                morePage = null
            }
        }
        "achievements" -> FullPageDialog("دستاوردها", onClose = { morePage = null }) {
            AchievementsScreen()
        }
        "level" -> FullPageDialog("سطح و XP", onClose = { morePage = null }) {
            LevelScreen()
        }
        "extras" -> FullPageDialog("شخصی‌سازی", onClose = { morePage = null }) {
            ProfileExtrasScreen()
        }
        "smart" -> FullPageDialog("گزارش هوشمند", onClose = { morePage = null }) {
            ActivityIntelligenceScreen()
        }
        "insights" -> FullPageDialog("تحلیل فعالیت", onClose = { morePage = null }) {
            ActivityInsightsScreen(insights, ActivityInsightsRepository.hourly(context))
        }
        "calendar" -> FullPageDialog("تقویم فعالیت و گزارش روزانه", onClose = { morePage = null }) {
            ActivityCalendarScreen(goal)
        }
        "history" -> FullPageDialog("تاریخچه ۳۰ روز اخیر", onClose = { morePage = null }) {
            androidx.compose.foundation.lazy.LazyColumn(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(4.dp)
            ) {
                items(StepHistory.recent(context, 30)) { item ->
                    Card(Modifier.fillMaxWidth()) {
                        ListItem(
                            headlineContent = { Text(item.first) },
                            trailingContent = { Text(item.second.toString() + " قدم") }
                        )
                    }
                }
            }
        }
        "challenges" -> FullPageDialog("چالش‌ها", onClose = { morePage = null }) { ChallengesScreen() }
        "health" -> FullPageDialog("Health Connect", onClose = { morePage = null }) {
            HealthConnectScreen()
        }
        "workout" -> FullPageDialog("تمرین پیاده‌روی", onClose = { morePage = null }) {
            WorkoutScreen()
        }
        "plan" -> FullPageDialog("برنامه افزایش قدم", onClose = { morePage = null }) {
            StepPlanScreen()
        }
        "backup" -> FullPageDialog("پشتیبان‌گیری و بازیابی", onClose = { morePage = null }) {
            BackupScreen()
        }
        "free" -> FullPageDialog("۲۰ قابلیت رایگان", onClose = { morePage = null }) {
            FreeFeaturesScreen()
        }
        "speedometer" -> FullPageDialog("سرعت‌سنج GPS", onClose = { morePage = null }) {
            SpeedometerScreen()
        }
        "gpsmap" -> FullPageDialog("نقشه GPS", onClose = { morePage = null }) {
            GpsMapScreen()
        }
        "smartreminders" -> FullPageDialog("یادآوری هوشمند", onClose = { morePage = null }) {
            SmartRemindersScreen()
        }
        "monthlyreport" -> FullPageDialog("گزارش ماهانه", onClose = { morePage = null }) {
            MonthlyReportScreen()
        }
        "weight" -> FullPageDialog("وزن و کالری", onClose = { morePage = null }) {
            WeightCalorieScreen()
        }
        "protools" -> FullPageDialog("ابزارهای حرفه‌ای", onClose = { morePage = null }) {
            ProToolsScreen(onGoalApplied = { goal = it })
        }

        "goal" -> FullPageDialog("تنظیم هدف", onClose = { morePage = null }) {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("هدف روزانه: " + goal + " قدم")
                Slider(
                    value = goal.toFloat(),
                    onValueChange = {
                        goal = ((it / 1000f).roundToInt() * 1000).coerceIn(1000, 30000)
                        val profile = ProfileRepository.load(context)
                        ProfileRepository.save(context, profile.copy(dailyGoal = goal))
                        prefs.edit().putInt("daily_goal", goal).apply()
                    },
                    valueRange = 1000f..30000f,
                    steps = 28
                )
                Text("هدف بین ۱۰۰۰ تا ۳۰۰۰۰ قدم قابل تنظیم است.")
            }
        }
    }

    if (showInitialProfile) {
        Dialog(onDismissRequest = {}) {
            Card(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 620.dp)
                    .padding(12.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("اطلاعات اولیه", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text("برای محاسبه دقیق‌تر کالری، مسافت و فعالیت، اطلاعات بدنی خودت را وارد کن.")
                    Spacer(Modifier.height(12.dp))
                    ProfileScreen {
                        ProfileRepository.markComplete(context)
                        showInitialProfile = false
                        profileName = ProfileRepository.load(context).name
                        goal = ProfileRepository.load(context).dailyGoal
                    }
                }
            }
        }
    }

    LaunchedEffect(info) {
        info?.let { message ->
            snackbarHostState.showSnackbar(message)
            info = null
        }
    }
}

@Composable
private fun HomePage(
    padding: PaddingValues,
    steps: Int,
    goal: Int,
    progress: Float,
    distanceKm: Double,
    calories: Double,
    walkingMinutes: Int,
    onGoalChanged: (Int) -> Unit,
    onManualActivityChanged: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val homeContext = LocalContext.current
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(
                Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val ringPrimary = MaterialTheme.colorScheme.primary
                val ringTertiary = MaterialTheme.colorScheme.tertiary
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(240.dp)) {
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = 36f
                        drawArc(
                            color = Color.Black.copy(alpha = 0.18f),
                            startAngle = -90f, sweepAngle = 360f, useCenter = false,
                            topLeft = Offset(stroke / 2, stroke / 2 + 10f),
                            size = Size(size.width - stroke, size.height - stroke),
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = ringPrimary.copy(alpha = 0.15f),
                            startAngle = -90f, sweepAngle = 360f, useCenter = false,
                            topLeft = Offset(stroke / 2, stroke / 2),
                            size = Size(size.width - stroke, size.height - stroke),
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                        if (progress > 0f) {
                            drawArc(
                                brush = Brush.sweepGradient(
                                    listOf(ringPrimary, ringTertiary, ringPrimary)
                                ),
                                startAngle = -90f, sweepAngle = 360f * progress,
                                useCenter = false,
                                topLeft = Offset(stroke / 2, stroke / 2),
                                size = Size(size.width - stroke, size.height - stroke),
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.DirectionsWalk, null, Modifier.size(40.dp))
                        Text(
                            steps.toString(),
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text("قدم امروز", style = MaterialTheme.typography.titleMedium)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text((progress * 100).toInt().toString() + "٪ از هدف " + goal + " قدم")
            }
        }

        // Adivery rewarded only; reward = +50 XP after a full watch.
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("🎁 تبلیغ جایزه‌ای", fontWeight = FontWeight.Bold)
                    Text("تماشا کن و ۵۰ امتیاز XP بگیر", style = MaterialTheme.typography.bodyMedium)
                }
                Button(onClick = {
                    val activity = homeContext as? ComponentActivity
                    if (activity == null) return@Button
                    GhadminoAdsManager.showRewarded(
                        activity,
                        onReward = {
                            LevelRepository.recordMission(homeContext)
                            Toast.makeText(homeContext, "آفرین! ۵۰ امتیاز XP گرفتی 🎉", Toast.LENGTH_LONG).show()
                        },
                        onUnavailable = {
                            Toast.makeText(homeContext, "تبلیغ جایزه‌ای هنوز آماده نیست؛ کمی بعد دوباره تلاش کن", Toast.LENGTH_LONG).show()
                        }
                    )
                }) { Text("تماشا") }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatCard(
                Modifier.weight(1f),
                Icons.Default.Route,
                "مسافت",
                String.format(java.util.Locale.US, "%.2f km", distanceKm),
                containerColor = Color(0xFFE6F0FF),
                contentColor = Color(0xFF244A78)
            )
            StatCard(
                Modifier.weight(1f),
                Icons.Default.LocalFireDepartment,
                "کالری",
                calories.toInt().toString() + " kcal",
                containerColor = Color(0xFFFFF0DF),
                contentColor = Color(0xFF80501F)
            )
            StatCard(
                Modifier.weight(1f),
                Icons.Default.DirectionsWalk,
                "زمان راه‌رفتن",
                walkingMinutes.toString() + " دقیقه",
                containerColor = Color(0xFFE3F4EF),
                contentColor = Color(0xFF245D50)
            )
        }

        // Remaining-to-goal helper (v1.0.3, additive; home design unchanged)
        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
        ) {
            Column(
                Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val remaining = (goal - steps).coerceAtLeast(0)
                if (remaining == 0) {
                    Text(
                        "🎉 هدف امروز کامل شد! آفرین",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text("هر قدم اضافه، یک رکورد تازه برای خودت است.")
                } else {
                    Text(
                        "🎯 تا هدف امروز: " + remaining + " قدم",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    LinearProgressIndicator(
                        progress = progress,
                        modifier = Modifier.fillMaxWidth().height(10.dp)
                    )
                    Text(
                        "حدود " + ((remaining + 99) / 100) + " دقیقه پیاده‌روی معمولی تا هدف مونده 🚶"
                    )
                }
            }
        }

        ManualActivityScreen(onChanged = onManualActivityChanged)

        Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        ) {
            Column(Modifier.padding(18.dp)) {
                Text("هدف روزانه", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(goal.toString() + " قدم", style = MaterialTheme.typography.titleLarge)
                Slider(
                    value = goal.toFloat(),
                    onValueChange = {
                        onGoalChanged(((it / 1000f).roundToInt() * 1000).coerceIn(1000, 30000))
                    },
                    valueRange = 1000f..30000f,
                    steps = 28
                )
            }
        }

        GhadminoBanner(modifier = Modifier.fillMaxWidth())

        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(Modifier.padding(18.dp)) {
                Text("وضعیت قدم‌شمار", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    if (StepCounterService.sensorAvailable)
                        "✓ حسگر قدم‌شمار فعال است"
                    else
                        "⚠ حسگر قدم‌شمار روی این گوشی پیدا نشد"
                )
                Text("شمارش قدم‌ها در پس‌زمینه ادامه پیدا می‌کند.")
            }
        }
    }
}


@Composable
private fun ToolsPage(onOpen: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("ابزارها", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("امکانات جدید قدمینو؛ همه رایگان و بدون هزینه.")
        GhadminoBanner(modifier = Modifier.fillMaxWidth())
        ToolCard("✨", "ابزارهای حرفه‌ای جدید", "آب روزانه، خواب، ضربان قلب، هدف هوشمند، تنفس، ارتفاع‌سنج و کارت امروز") { onOpen("protools") }
        ToolCard("🚀", "سرعت‌سنج GPS", "سرعت لحظه‌ای، میانگین، بیشترین، مسافت و زمان") { onOpen("speedometer") }
        ToolCard("🗺️", "نقشه GPS مسیر", "مسیر پیاده‌روی روی نقشه رایگان OpenStreetMap") { onOpen("gpsmap") }
        ToolCard("💧", "یادآوری هوشمند", "یادآوری آب خوردن و راه رفتن، روی خود گوشی") { onOpen("smartreminders") }
        ToolCard("📄", "گزارش ماهانه PDF", "گزارش ۳۰ روز اخیر به صورت PDF") { onOpen("monthlyreport") }
        ToolCard("⚖️", "وزن و کالری", "ثبت وزن و نمودار سه‌بعدی وزن و کالری") { onOpen("weight") }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun ToolCard(emoji: String, title: String, description: String, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(emoji, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(description, style = MaterialTheme.typography.bodyMedium)
            }
            Button(onClick = onClick, shape = RoundedCornerShape(14.dp)) { Text("ورود") }
        }
    }
}

@Composable
private fun MorePage(
    profileName: String,
    onOpen: (String) -> Unit
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("امکانات قدمینو", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("بخش‌های کاربردی برنامه در صفحه‌های جداگانه قرار گرفته‌اند.")
        GhadminoBanner(modifier = Modifier.fillMaxWidth())
        MoreItem("✨", "ابزارهای حرفه‌ای جدید", "آب، خواب، ضربان، هدف هوشمند، تنفس و کشش، ارتفاع و اشتراک امروز") { onOpen("protools") }
        MoreItem("🏆", "دستاوردها", "مدال‌ها و نشان‌های پیشرفت") { onOpen("achievements") }
        MoreItem("🎁", "امکانات رایگان", "ابزارها و قابلیت‌های در دسترس همه کاربران") { onOpen("free") }
        MoreItem("⭐", "سطح و XP", "سطح کاربر و میزان پیشرفت") { onOpen("level") }
        MoreItem("🎨", "شخصی‌سازی رایگان", "قاب‌ها، نشان‌ها و امکانات بدون پرداخت") { onOpen("extras") }
        MoreItem("📅", "تقویم فعالیت", "انتخاب هر روز و مشاهده گزارش واقعی همان روز") { onOpen("calendar") }
        MoreItem("📊", "گزارش هوشمند", "روند، رکورد و پیش‌بینی فعالیت") { onOpen("smart") }
        MoreItem("📈", "تحلیل فعالیت", "امتیاز، فعالیت ساعتی و پیش‌بینی هدف") { onOpen("insights") }
        MoreItem("🏃", "تمرین پیاده‌روی", "شروع، توقف و ثبت یک جلسه واقعی") { onOpen("workout") }
        MoreItem("📆", "برنامه افزایش قدم", "هدف‌گذاری تدریجی و قابل پیگیری") { onOpen("plan") }
        MoreItem("🧰", "۲۰ قابلیت رایگان", "۲۰ ابزار کاربردی برای منبع قدم، Health Connect، رکورد، هدف، خروجی و عیب‌یابی") { onOpen("free") }
        MoreItem("🚀", "سرعت‌سنج GPS", "سرعت لحظه‌ای، میانگین، بیشترین، مسافت و زمان؛ رایگان") { onOpen("speedometer") }
        MoreItem("🗺️", "نقشه GPS مسیر", "مسیر پیاده‌روی روی نقشه رایگان") { onOpen("gpsmap") }
        MoreItem("💧", "یادآوری هوشمند", "یادآوری آب خوردن و راه رفتن، روی خود گوشی") { onOpen("smartreminders") }
        MoreItem("📄", "گزارش ماهانه PDF", "گزارش ۳۰ روز اخیر به صورت PDF") { onOpen("monthlyreport") }
        MoreItem("⚖️", "وزن و کالری", "ثبت وزن و نمودار سه‌بعدی وزن و کالری") { onOpen("weight") }
        GhadminoNativeAdCards(videoOnly = true)
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun MoreItem(
    emoji: String,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    val tone = (title.hashCode() and Int.MAX_VALUE) % 4
    val container = when (tone) {
        0 -> MaterialTheme.colorScheme.primaryContainer
        1 -> MaterialTheme.colorScheme.secondaryContainer
        2 -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = container)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(emoji, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(description, style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = onClick) { Text("ورود") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullPageDialog(
    title: String,
    onClose: () -> Unit,
    content: @Composable () -> Unit
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(dismissOnClickOutside = false)
    ) {
        Surface(
            Modifier.fillMaxWidth().fillMaxHeight(0.92f),
            color = MaterialTheme.colorScheme.background,
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp
        ) {
            Column(Modifier.fillMaxSize()) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Text("‹", style = MaterialTheme.typography.headlineMedium)
                        }
                    }
                )
                Box(
                    Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp).navigationBarsPadding()
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
fun StatCard(
    modifier: Modifier,
    icon: ImageVector,
    title: String,
    value: String,
    containerColor: Color,
    contentColor: Color
) {
    Card(
        modifier.heightIn(min = 112.dp),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
        colors = CardDefaults.cardColors(
            containerColor = containerColor
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, null, tint = contentColor)
            Spacer(Modifier.height(6.dp))
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1
            )
            Text(
                value,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}
