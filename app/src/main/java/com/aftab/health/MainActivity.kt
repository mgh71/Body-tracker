package com.aftab.health

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private val Ink = Color(0xFF131B2B)
private val Muted = Color(0xFF718096)
private val Teal = Color(0xFF16B8A6)
private val CanvasBg = Color(0xFFF4F7FA)
private val Card = Color.White

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { AftabApp() } }
}

private enum class Page { HOME, TRENDS, COACH, PROFILE }
private data class Snapshot(val steps: Long? = null, val weight: Double? = null, val heart: Long? = null, val sleepHours: Double? = null, val workouts: Int? = null)

@Composable fun AftabApp() {
    val context = LocalContext.current
    val db = remember { HealthDb(context) }
    val prefs = remember { context.getSharedPreferences("aftab", 0) }
    var persian by remember { mutableStateOf(prefs.getBoolean("persian", true)) }
    var page by remember { mutableStateOf(Page.HOME) }
    var snapshot by remember { mutableStateOf(Snapshot()) }
    var notice by remember { mutableStateOf("") }
    var showImport by remember { mutableStateOf(false) }
    var showEntry by remember { mutableStateOf(false) }
    var showBackend by remember { mutableStateOf(false) }
    var showGoal by remember { mutableStateOf(false) }
    var backendUrl by remember { mutableStateOf(prefs.getString("ai_url", "") ?: "") }
    var appToken by remember { mutableStateOf("") }
    var weightGoal by remember { mutableDoubleStateOf(prefs.getFloat("goal", 70f).toDouble()) }
    val scope = rememberCoroutineScope()
    val requested = remember {
        setOf(HealthPermission.getReadPermission(StepsRecord::class), HealthPermission.getReadPermission(HeartRateRecord::class), HealthPermission.getReadPermission(SleepSessionRecord::class), HealthPermission.getReadPermission(WeightRecord::class), HealthPermission.getReadPermission(ExerciseSessionRecord::class))
    }
    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if (granted.isNotEmpty()) scope.launch { snapshot = readSnapshot(context) }
        else notice = if (persian) "دسترسی‌ها کامل نیستند؛ هر زمان خواستی دوباره تلاش کن." else "Some permissions were declined. You can try again anytime."
    }
    val refreshHealth = { permissionLauncher.launch(requested) }
    val strings = Strings(persian)
    CompositionLocalProvider(LocalLayoutDirection provides if (persian) LayoutDirection.Rtl else LayoutDirection.Ltr) {
    Scaffold(containerColor = CanvasBg, bottomBar = { NavBar(page, persian) { page = it } }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Header(persian, { persian = !persian; prefs.edit().putBoolean("persian", persian).apply() }, { page = Page.PROFILE })
            if (notice.isNotBlank()) Text(notice, Modifier.fillMaxWidth().background(Color(0xFFE0F7F3)).padding(horizontal = 18.dp, vertical = 9.dp), color = Ink, fontSize = 12.sp)
            when (page) {
                Page.HOME -> HomePage(strings, snapshot, db, weightGoal, { showEntry = true }, { showImport = true }, { refreshHealth() }, { showGoal = true })
                Page.TRENDS -> TrendsPage(strings, db, snapshot)
                Page.COACH -> CoachPage(strings, backendUrl, appToken, { showBackend = true })
                Page.PROFILE -> ProfilePage(strings, snapshot, { refreshHealth() }, { showImport = true }, { showBackend = true }, { notice = if (persian) "داده‌های ثبت‌شده فقط روی این دستگاه ذخیره شده‌اند." else "Your entries are stored on this device." })
            }
        }
    }
    if (showImport) ImportDialog(strings, onDismiss = { showImport = false }, onSave = { parsed, raw -> parsed.forEach { db.add(it.type, it.value) }; db.addNote(raw); showImport = false; notice = strings.saved })
    if (showEntry) EntryDialog(strings, onDismiss = { showEntry = false }, onSave = { type, value -> db.add(type, value); showEntry = false; notice = strings.saved })
    if (showBackend) BackendDialog(persian, backendUrl, appToken, { showBackend = false }) { url, token -> backendUrl = url; appToken = token; prefs.edit().putString("ai_url", url).apply(); showBackend = false }
    if (showGoal) GoalDialog(persian, weightGoal, { showGoal = false }) { target -> weightGoal = target; prefs.edit().putFloat("goal", target.toFloat()).apply(); showGoal = false }
    }
}

private class Strings(val fa: Boolean) {
    val home = if (fa) "خانه" else "Home"; val trends = if (fa) "روندها" else "Trends"; val coach = if (fa) "مربی" else "Coach"; val profile = if (fa) "پروفایل" else "Profile"
    val today = if (fa) "نمای کلی امروز" else "TODAY AT A GLANCE"; val goal = if (fa) "هدف وزن" else "WEIGHT GOAL"; val add = if (fa) "ثبت داده" else "Add entry"; val import = if (fa) "ورود خلاصه گفتگو" else "Import chat summary"
    val connect = if (fa) "اتصال سلامت" else "Connect health data"; val unavailable = if (fa) "هنوز داده‌ای همگام نشده" else "No synced data yet"; val steps = if (fa) "قدم" else "Steps"; val heart = if (fa) "ضربان قلب" else "Heart rate"; val sleep = if (fa) "خواب" else "Sleep"; val weight = if (fa) "وزن" else "Weight"
    val workouts = if (fa) "تمرین امروز" else "Workouts"
    val weekly = if (fa) "این هفته" else "THIS WEEK"; val entries = if (fa) "آخرین ثبت‌ها" else "RECENT ENTRIES"; val insight = if (fa) "بینش روزانه" else "DAILY INSIGHT"; val saved = if (fa) "ذخیره شد" else "Saved"
}

@Composable private fun Header(fa: Boolean, toggle: () -> Unit, profile: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(Card).padding(horizontal = 20.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text("AFTAB", fontWeight = FontWeight.Black, fontSize = 21.sp, color = Ink, letterSpacing = 2.sp); Text(if (fa) "همراه سلامت روزانه" else "YOUR DAILY HEALTH COMPANION", fontSize = 9.sp, color = Muted, letterSpacing = 1.sp) }
        Text(if (fa) "EN" else "فا", modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { toggle() }.background(CanvasBg).padding(horizontal = 13.dp, vertical = 8.dp), color = Ink, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(10.dp)); IconButton(onClick = profile) { Icon(Icons.Default.Person, null, tint = Ink) }
    }
}

@Composable private fun HomePage(s: Strings, data: Snapshot, db: HealthDb, goal: Double, add: () -> Unit, import: () -> Unit, connect: () -> Unit, editGoal: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(s.today, color = Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold); Text(if (s.fa) LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("EEEE، d MMMM", java.util.Locale("fa"))) else LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("EEEE, MMM d")), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold) }; Icon(Icons.Default.WbSunny, null, tint = Color(0xFFF4AE41), modifier = Modifier.size(28.dp)) } }
        item { GoalCard(s, data.weight, goal, editGoal) }
        item { Text(s.today, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
        item { MetricGrid(s, data) }
        item { IntakeCard(s, db) }
        item { CardBox { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.AutoAwesome, null, tint = Teal); Spacer(Modifier.width(10.dp)); Column { Text(s.insight, fontWeight = FontWeight.Bold, color = Ink); Text(if (s.fa) "با ثبت چند روز داده، الگوها و پیشنهادهای شخصی اینجا نمایش داده می‌شوند." else "After a few days of entries, your personal patterns and suggestions will appear here.", color = Muted, fontSize = 12.sp) } } } }
        item { ButtonRow(s, add, import) }
        item { OutlinedButton(onClick = connect, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) { Icon(Icons.Default.Watch, null); Spacer(Modifier.width(7.dp)); Text(s.connect) } }
        item { Text(s.entries, color = Muted, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.sp) }
        items(db.recent().size) { idx -> EntryRow(db.recent()[idx], s.fa) }
    }
}

@Composable private fun GoalCard(s: Strings, current: Double?, goal: Double, edit: () -> Unit) {
    Card(Modifier.clickable(onClick=edit), shape = RoundedCornerShape(23.dp), colors = CardDefaults.cardColors(containerColor = Ink)) {
        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(s.goal, color = Color(0xFFAAB6C7), fontSize = 10.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.height(6.dp)); Text(current?.let { "%.1f kg".format(it) } ?: "— kg", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 32.sp); Text(if (s.fa) "هدف: %.1f کیلوگرم".format(goal) else "Target: %.1f kg".format(goal), color = Color(0xFFCAD4E1), fontSize = 12.sp); Spacer(Modifier.height(12.dp)); LinearProgressIndicator(progress = { if (current == null) 0f else (1f - kotlin.math.abs(goal-current)/maxOf(goal,1.0)).toFloat().coerceIn(.08f,.96f) }, color = Teal, trackColor = Color(0xFF334154), modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)) }
            Spacer(Modifier.width(16.dp)); Box(contentAlignment = Alignment.Center) { Canvas(Modifier.size(78.dp)) { drawArc(Teal, -90f, if(current==null) 40f else 245f, false, style = Stroke(width=8.dp.toPx(), cap=StrokeCap.Round)) }; Icon(Icons.Default.MonitorWeight, null, tint = Color.White) }
        }
    }
}

@Composable private fun MetricGrid(s: Strings, d: Snapshot) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { MetricCard(Icons.Default.DirectionsWalk, s.steps, d.steps?.toString() ?: "—", if(d.steps==null) s.unavailable else "Health Connect", Modifier.weight(1f)); MetricCard(Icons.Default.Favorite, s.heart, d.heart?.let { "$it bpm" } ?: "—", if(d.heart==null) s.unavailable else "Health Connect", Modifier.weight(1f)) }; Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { MetricCard(Icons.Default.Bedtime, s.sleep, d.sleepHours?.let { "%.1f h".format(it) } ?: "—", if(d.sleepHours==null) s.unavailable else "Health Connect", Modifier.weight(1f)); MetricCard(Icons.Default.FitnessCenter, s.workouts, d.workouts?.toString() ?: "—", if(d.workouts==null) s.unavailable else "Health Connect", Modifier.weight(1f)) } }
}
@Composable private fun MetricCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, value: String, detail: String, modifier: Modifier) { Card(modifier, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Card)) { Column(Modifier.padding(14.dp)) { Icon(icon, null, tint = Teal); Spacer(Modifier.height(9.dp)); Text(value, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Ink); Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Ink); Text(detail, fontSize = 9.sp, color = Muted, maxLines = 1) } } }
@Composable private fun CardBox(content: @Composable ColumnScope.() -> Unit) { Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Card)) { Column(Modifier.fillMaxWidth().padding(16.dp), content = content) } }
@Composable private fun IntakeCard(s:Strings, db:HealthDb) { CardBox { Text(if(s.fa) "تغذیه و آب امروز" else "TODAY'S NUTRITION & WATER", color=Muted, fontSize=11.sp, fontWeight=FontWeight.Bold); Spacer(Modifier.height(10.dp)); Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) { IntakeValue(if(s.fa) "آب" else "Water", db.sumToday("Water"), "ml"); IntakeValue(if(s.fa) "کالری" else "Calories", db.sumToday("Calories"), "kcal"); IntakeValue(if(s.fa) "پروتئین" else "Protein", db.sumToday("Protein"), "g") }; Text(if(s.fa) "برای افزودن از دکمه ثبت داده استفاده کن." else "Use Add entry to log intake.", color=Muted, fontSize=10.sp) } }
@Composable private fun IntakeValue(label:String, value:Double, unit:String) { Column { Text(if(value==0.0) "—" else "%.0f %s".format(value,unit), color=Ink, fontWeight=FontWeight.Bold, fontSize=14.sp); Text(label, color=Muted, fontSize=10.sp) } }
@Composable private fun ButtonRow(s: Strings, add: () -> Unit, import: () -> Unit) { Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { Button(onClick = add, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Teal), shape = RoundedCornerShape(14.dp)) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text(s.add, fontSize = 12.sp) }; OutlinedButton(onClick = import, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Icon(Icons.Default.UploadFile, null); Spacer(Modifier.width(4.dp)); Text(s.import, fontSize = 11.sp, maxLines = 1) } } }

@Composable private fun TrendsPage(s: Strings, db: HealthDb, d: Snapshot) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text(s.trends, color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
        item { CardBox { Text(s.weekly, color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.height(12.dp)); TrendChart(db.weights()); Spacer(Modifier.height(10.dp)); Text(if(s.fa) "وزن — ثبت‌های دستی" else "Weight — manually entered data", color = Muted, fontSize = 11.sp) } }
        item { MetricGrid(s,d) }
        item { CardBox { Text(if(s.fa) "خلاصه هفته" else "WEEKLY SUMMARY", color=Muted, fontSize=11.sp, fontWeight=FontWeight.Bold); Spacer(Modifier.height(8.dp)); Text(if(s.fa) "روندها پس از ثبت یا همگام‌سازی داده‌ها در این بخش به‌روز می‌شوند." else "Trends update as you log or sync your data.", color=Ink) } }
    }
}

@Composable private fun TrendChart(values: List<Double>) {
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val points = (values.takeLast(7).ifEmpty { listOf(0.0,0.0,0.0,0.0,0.0,0.0,0.0) })
        val lo = points.minOrNull() ?: 0.0; val hi = points.maxOrNull() ?: 1.0; val range = (hi-lo).coerceAtLeast(1.0)
        for(i in 0..3) drawLine(Color(0xFFE9EFF4), Offset(0f,size.height*i/3), Offset(size.width,size.height*i/3), 1.dp.toPx())
        if(points.any { it > 0 }) { val path = Path(); points.forEachIndexed { i,v -> val x = size.width*i/(points.size-1).coerceAtLeast(1); val y = size.height - ((v-lo)/range*size.height*.78f + size.height*.1f).toFloat(); if(i==0) path.moveTo(x,y) else path.lineTo(x,y) }; drawPath(path, Teal, style=Stroke(4.dp.toPx(), cap=StrokeCap.Round, join=StrokeJoin.Round, pathEffect=PathEffectCorner)); points.forEachIndexed { i,v -> val x=size.width*i/(points.size-1).coerceAtLeast(1); val y=size.height-((v-lo)/range*size.height*.78f+size.height*.1f).toFloat(); drawCircle(Teal,5.dp.toPx(),Offset(x,y)) } }
    }
}
private val PathEffectCorner get() = PathEffect.cornerPathEffect(8f)

@Composable private fun CoachPage(s: Strings, backendUrl: String, appToken: String, configure: () -> Unit) {
    var prompt by remember { mutableStateOf("") }; var reply by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; val scope = rememberCoroutineScope()
    LazyColumn(Modifier.fillMaxSize(), contentPadding=PaddingValues(18.dp), verticalArrangement=Arrangement.spacedBy(14.dp)) {
        item { Text(if(s.fa) "مربی هوشمند" else "AI COACH", color=Ink,fontSize=24.sp,fontWeight=FontWeight.Bold) }
        item { CardBox { Icon(Icons.Default.AutoAwesome,null,tint=Teal); Spacer(Modifier.height(8.dp)); Text(if(s.fa) "پاسخ‌گویی هوشمند از طریق سرور شما" else "AI replies through your backend", fontWeight=FontWeight.Bold,color=Ink); Text(if(s.fa) "کلید OpenAI فقط روی سرور نگهداری می‌شود. داده‌ای به هوش مصنوعی ارسال نمی‌شود تا زمانی که خودت سوال را بفرستی." else "Your OpenAI key stays on the server. No data is sent until you submit a question.",color=Muted,fontSize=13.sp); TextButton(onClick=configure){Text(if(s.fa) "تنظیم اتصال سرور" else "Configure backend")} } }
        item { OutlinedTextField(prompt,{prompt=it}, modifier=Modifier.fillMaxWidth(), label={Text(if(s.fa) "سوال درباره تمرین یا تغذیه" else "Ask about training or nutrition")}, minLines=3, shape=RoundedCornerShape(16.dp)) }
        item { Button(enabled=!busy,onClick={ if(backendUrl.isBlank() || appToken.isBlank()) { reply=if(s.fa) "ابتدا اتصال سرور را تنظیم کن." else "Configure the backend connection first." } else { busy=true; reply=""; scope.launch { reply=askCoach(backendUrl,appToken,prompt).getOrElse { if(s.fa) "ارتباط با سرور برقرار نشد. آدرس و اتصال را بررسی کن." else "Could not reach the backend. Check the URL and connection." }; busy=false } } }, modifier=Modifier.fillMaxWidth(), colors=ButtonDefaults.buttonColors(containerColor=Teal)) { Text(if(busy) (if(s.fa) "در حال دریافت…" else "Thinking…") else if(s.fa) "پرسیدن از مربی" else "Ask coach") } }
        if(reply.isNotBlank()) item { CardBox { Text(reply,color=Ink) } }
        item { Text(if(s.fa) "بینش هفتگی" else "WEEKLY INSIGHTS",color=Muted,fontSize=11.sp,fontWeight=FontWeight.Bold) }
        item { CardBox { Text(if(s.fa) "داده‌های شخصی و خلاصه‌های گفتگو پیش از تحلیل مرور و تأیید می‌شوند." else "Personal data and imported summaries are reviewed before analysis.",color=Ink) } }
    }
}

@Composable private fun ProfilePage(s: Strings, d: Snapshot, connect: () -> Unit, import: () -> Unit, configureAi: () -> Unit, privacy: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item { Text(s.profile,color=Ink,fontSize=24.sp,fontWeight=FontWeight.Bold) }
        item { CardBox { Text(if(s.fa) "دستگاه و داده سلامت" else "DEVICE & HEALTH DATA",color=Muted,fontSize=11.sp,fontWeight=FontWeight.Bold); Spacer(Modifier.height(8.dp)); Text(if(s.fa) "مدل مچ‌بند: هنوز شناسایی نشده" else "Band model: not identified yet",color=Ink,fontWeight=FontWeight.SemiBold); Text(if(s.fa) "در Mi Fitness، همگام‌سازی با Health Connect را فعال کن؛ سپس نوع داده و دسترسی‌ها را اینجا انتخاب کن. سازگاری به مدل و نسخه برنامه بستگی دارد." else "In Mi Fitness, enable Health Connect sync. Then choose data types and permissions here. Support depends on your band model and app version.",color=Muted,fontSize=12.sp); Spacer(Modifier.height(10.dp)); Button(onClick=connect, colors=ButtonDefaults.buttonColors(containerColor=Teal)) { Text(s.connect) } } }
        item { SettingCard(if(s.fa) "خلاصه گفتگوها" else "Chat summaries", if(s.fa) "بازبینی و افزودن اطلاعات با تأیید" else "Review and add with confirmation", Icons.Default.UploadFile, import) }
        item { SettingCard(if(s.fa) "مربی هوشمند" else "AI coach", if(s.fa) "اتصال اختیاری به سرور شخصی" else "Optional connection to your backend", Icons.Default.AutoAwesome, configureAi) }
        item { SettingCard(if(s.fa) "حریم خصوصی" else "Privacy", if(s.fa) "داده‌ها محلی می‌مانند؛ همگام‌سازی ابری اختیاری" else "Local-first; cloud sync is optional", Icons.Default.Lock, privacy) }
        item { CardBox { Text(if(s.fa) "اتصال ابری در این نسخه هنوز پیکربندی نشده است." else "Cloud sync is not configured in this build.",color=Muted,fontSize=12.sp) } }
    }
}

@Composable private fun BackendDialog(fa:Boolean, currentUrl:String, currentToken:String, dismiss:()->Unit, save:(String,String)->Unit) {
    var url by remember { mutableStateOf(currentUrl) }; var token by remember { mutableStateOf(currentToken) }
    AlertDialog(onDismissRequest=dismiss,title={Text(if(fa) "اتصال مربی هوشمند" else "Configure AI coach")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){Text(if(fa) "آدرس HTTPS سرور واسط را وارد کن. کلید OpenAI را اینجا وارد نکن؛ فقط توکن دسترسی سرور لازم است." else "Enter your HTTPS proxy URL. Never enter your OpenAI key here; only the backend access token is used.",color=Muted,fontSize=12.sp);OutlinedTextField(url,{url=it},label={Text(if(fa) "آدرس سرور" else "Backend URL")},singleLine=true);OutlinedTextField(token,{token=it},label={Text(if(fa) "توکن سرور" else "Backend token")},singleLine=true)}},confirmButton={TextButton(onClick={ save(url.trim().trimEnd('/'),token.trim()) }){Text(if(fa) "ذخیره" else "Save")}},dismissButton={TextButton(onClick=dismiss){Text(if(fa) "لغو" else "Cancel")}})
}

private suspend fun askCoach(baseUrl:String, token:String, prompt:String):Result<String> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    runCatching {
        require(baseUrl.startsWith("https://")) { "Use HTTPS for the backend" }
        require(prompt.isNotBlank()) { "Prompt is empty" }
        val connection=java.net.URL("${baseUrl.trimEnd('/')}/api/coach").openConnection() as java.net.HttpURLConnection
        connection.requestMethod="POST"; connection.connectTimeout=12000; connection.readTimeout=45000; connection.doOutput=true
        connection.setRequestProperty("Authorization","Bearer $token"); connection.setRequestProperty("Content-Type","application/json")
        connection.outputStream.use { it.write(org.json.JSONObject().put("prompt",prompt).toString().toByteArray(Charsets.UTF_8)) }
        val code=connection.responseCode; val stream=if(code in 200..299) connection.inputStream else connection.errorStream
        val body=stream.bufferedReader().use{it.readText()}; connection.disconnect()
        check(code in 200..299) { "Backend returned $code" }
        org.json.JSONObject(body).optString("answer").ifBlank { "No response text was returned." }
    }
}
@Composable private fun SettingCard(title:String,subtitle:String,icon:androidx.compose.ui.graphics.vector.ImageVector,click:()->Unit) { Card(Modifier.fillMaxWidth().clickable(onClick=click),shape=RoundedCornerShape(16.dp),colors=CardDefaults.cardColors(containerColor=Card)){ Row(Modifier.padding(15.dp),verticalAlignment=Alignment.CenterVertically){ Icon(icon,null,tint=Teal);Spacer(Modifier.width(12.dp));Column { Text(title,color=Ink,fontWeight=FontWeight.SemiBold);Text(subtitle,color=Muted,fontSize=11.sp) };Spacer(Modifier.weight(1f));Icon(Icons.Default.ChevronRight,null,tint=Muted) } } }

@Composable private fun NavBar(page:Page,fa:Boolean,select:(Page)->Unit) { NavigationBar(containerColor=Card) { val names=if(fa) listOf("خانه","روند","مربی","پروفایل") else listOf("Home","Trends","Coach","Profile"); val icons=listOf(Icons.Default.Home,Icons.Default.ShowChart,Icons.Default.AutoAwesome,Icons.Default.Person); Page.entries.forEachIndexed { i,p -> NavigationBarItem(selected=page==p,onClick={select(p)},icon={Icon(icons[i],null)},label={Text(names[i],fontSize=9.sp)},colors=NavigationBarItemDefaults.colors(selectedIconColor=Teal,indicatorColor=Color(0xFFE0F7F3))) } } }

@Composable
private fun EntryDialog(
    s: Strings,
    onDismiss: () -> Unit,
    onSave: (String, Double) -> Unit,
) {
    val types = if (s.fa) listOf("وزن", "آب", "کالری", "پروتئین") else listOf("Weight", "Water", "Calories", "Protein")
    var selectedType by remember(s.fa) { mutableStateOf(types.first()) }
    var amountText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (s.fa) "ثبت اطلاعات" else "Add an entry") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    types.forEach { label ->
                        FilterChip(
                            selected = selectedType == label,
                            onClick = { selectedType = label },
                            label = { Text(label, fontSize = 10.sp) },
                        )
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text(if (s.fa) "مقدار" else "Amount") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val amount = amountText.replace(',', '.').toDoubleOrNull()
                val canonicalType = listOf("Weight", "Water", "Calories", "Protein").getOrNull(types.indexOf(selectedType))
                if (amount != null && canonicalType != null) onSave(canonicalType, amount)
            }) { Text(if (s.fa) "ذخیره" else "Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (s.fa) "لغو" else "Cancel") }
        },
    )
}

internal data class Parsed(val type:String,val value:Double,val unit:String)
internal fun parseSummary(text:String):List<Parsed> {
    val normalized = text.map { c -> when(c) { in '۰'..'۹' -> ('0'.code + c.code - '۰'.code).toChar(); in '٠'..'٩' -> ('0'.code + c.code - '٠'.code).toChar(); else -> c } }.joinToString("")
    val out=mutableListOf<Parsed>(); val rules=listOf(Triple(Regex("(?i)(?:weight|وزن)\\s*[:=]?\\s*(\\d{2,3}(?:[.,]\\d+)?)\\s*(?:kg|کیلو)?"),"Weight","kg"),Triple(Regex("(?i)(\\d{3,5})\\s*(?:steps|قدم)"),"Steps","steps"),Triple(Regex("(?i)(\\d{1,2}(?:[.,]\\d+)?)\\s*(?:hours? sleep|ساعت خواب)"),"Sleep","hours"),Triple(Regex("(?i)(\\d{2,4})\\s*(?:kcal|calories|کالری)"),"Calories","kcal"))
    rules.forEach { (re,type,unit) -> re.findAll(normalized).forEach { m -> m.groupValues.getOrNull(1)?.replace(',','.')?.toDoubleOrNull()?.let { out.add(Parsed(type,it,unit)) } } }; return out.distinctBy { "${it.type}:${it.value}" }.take(30)
}

@Composable private fun ImportDialog(s:Strings,onDismiss:()->Unit,onSave:(List<Parsed>,String)->Unit) { var text by remember { mutableStateOf("") }; val parsed=remember(text){parseSummary(text)}
    AlertDialog(onDismissRequest=onDismiss,title={Text(if(s.fa) "ورود خلاصه گفتگو" else "Import chat summary")},text={ Column(verticalArrangement=Arrangement.spacedBy(8.dp)){ Text(if(s.fa) "متن را وارد کن؛ موارد پیدا شده را بررسی و سپس ذخیره کن." else "Paste a summary. Review detected items before saving.",color=Muted,fontSize=12.sp); OutlinedTextField(text,{text=it},modifier=Modifier.fillMaxWidth(),minLines=4,maxLines=7,placeholder={Text(if(s.fa) "مثال: وزن ۶۸ کیلو..." else "Example: weight 68 kg...")}); if(text.isNotBlank()){ Text(if(s.fa) "موارد شناسایی‌شده: ${parsed.size}" else "Detected items: ${parsed.size}",fontWeight=FontWeight.Bold); parsed.forEach{ Text("• ${it.type}: ${it.value} ${it.unit}",fontSize=12.sp) }; if(parsed.isEmpty()) Text(if(s.fa) "مقدار مشخصی شناسایی نشد؛ متن خام پس از تأیید ذخیره می‌شود." else "No structured values found; raw text can still be saved after confirmation.",color=Muted,fontSize=11.sp) } } },confirmButton={TextButton(onClick={if(text.isNotBlank())onSave(parsed,text)}){Text(if(s.fa) "تأیید و ذخیره" else "Confirm & save")}},dismissButton={TextButton(onClick=onDismiss){Text(if(s.fa) "لغو" else "Cancel")}})
}

private suspend fun readSnapshot(context:android.content.Context):Snapshot = try {
    val client=HealthConnectClient.getOrCreate(context); val now=Instant.now(); val start=LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant()
    val steps=runCatching { client.readRecords(ReadRecordsRequest(StepsRecord::class,TimeRangeFilter.between(start,now))).records.sumOf{it.count} }.getOrNull()
    val heart=runCatching { client.readRecords(ReadRecordsRequest(HeartRateRecord::class,TimeRangeFilter.between(start,now))).records.flatMap{it.samples}.map{it.beatsPerMinute}.average().takeIf{it.isFinite()}?.toLong() }.getOrNull()
    val weight=runCatching { client.readRecords(ReadRecordsRequest(WeightRecord::class,TimeRangeFilter.between(now.minusSeconds(86400L*30),now))).records.maxByOrNull{it.time}?.weight?.inKilograms }.getOrNull()
    val sleep=runCatching { client.readRecords(ReadRecordsRequest(SleepSessionRecord::class,TimeRangeFilter.between(start,now))).records.sumOf{java.time.Duration.between(it.startTime,it.endTime).toMinutes()}.div(60.0).takeIf{it>0} }.getOrNull()
    val workouts=runCatching { client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class,TimeRangeFilter.between(start,now))).records.size }.getOrNull()
    Snapshot(steps,weight,heart,sleep,workouts)
} catch (_:Exception) { Snapshot() }

private class HealthDb(context:android.content.Context):android.database.sqlite.SQLiteOpenHelper(context,"aftab_local.db",null,1) {
    override fun onCreate(db:android.database.sqlite.SQLiteDatabase) { db.execSQL("CREATE TABLE entries(id INTEGER PRIMARY KEY AUTOINCREMENT, type TEXT NOT NULL, value REAL, note TEXT, created TEXT NOT NULL)") }
    override fun onUpgrade(db:android.database.sqlite.SQLiteDatabase,oldVersion:Int,newVersion:Int) {}
    fun add(type:String,value:Double) { writableDatabase.execSQL("INSERT INTO entries(type,value,created) VALUES(?,?,?)", arrayOf(type,value,System.currentTimeMillis().toString())) }
    fun addNote(note:String) { writableDatabase.execSQL("INSERT INTO entries(type,note,created) VALUES(?,?,?)", arrayOf("Imported summary",note,System.currentTimeMillis().toString())) }
    fun recent():List<Triple<String,String,String>> { val out=mutableListOf<Triple<String,String,String>>(); readableDatabase.rawQuery("SELECT type,value,note FROM entries ORDER BY id DESC LIMIT 8",null).use { while(it.moveToNext()) out.add(Triple(it.getString(0),if(it.isNull(1)) "" else it.getString(1),if(it.isNull(2)) "" else it.getString(2))) }; return out }
    fun weights():List<Double> { val out=mutableListOf<Double>(); readableDatabase.rawQuery("SELECT value FROM entries WHERE type IN ('Weight','وزن') AND value IS NOT NULL ORDER BY id DESC LIMIT 7",null).use{while(it.moveToNext()) out.add(it.getDouble(0))}; return out.reversed() }
    fun sumToday(type:String):Double { val start=LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(); readableDatabase.rawQuery("SELECT COALESCE(SUM(value),0) FROM entries WHERE type=? AND value IS NOT NULL AND CAST(created AS INTEGER)>=?",arrayOf(type,start.toString())).use { return if(it.moveToFirst()) it.getDouble(0) else 0.0 } }
}
@Composable private fun EntryRow(e:Triple<String,String,String>,fa:Boolean) { CardBox { Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.FiberManualRecord,null,tint=Teal,modifier=Modifier.size(10.dp));Spacer(Modifier.width(10.dp));Column { Text(e.first,color=Ink,fontWeight=FontWeight.SemiBold,fontSize=13.sp);Text(if(e.second.isNotEmpty()) e.second else e.third.take(80),color=Muted,fontSize=11.sp,maxLines=1) } } } }
@Composable private fun GoalDialog(fa:Boolean,current:Double,dismiss:()->Unit,save:(Double)->Unit) { var value by remember(current){mutableStateOf("%.1f".format(current))}; AlertDialog(onDismissRequest=dismiss,title={Text(if(fa) "هدف وزن" else "Weight goal")},text={OutlinedTextField(value,{value=it},label={Text(if(fa) "کیلوگرم" else "Kilograms")},singleLine=true)},confirmButton={TextButton(onClick={value.replace(',','.').toDoubleOrNull()?.takeIf{it in 20.0..400.0}?.let(save)}){Text(if(fa) "ذخیره" else "Save")}},dismissButton={TextButton(onClick=dismiss){Text(if(fa) "لغو" else "Cancel")}}) }
