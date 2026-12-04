package com.chatora.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType

private val Purple = Color(0xFF6C3BFF)
private val Mint = Color(0xFF00D9B5)
private val Navy = Color(0xFF121225)
private val Ice = Color(0xFFF5F5FF)
private val tabs = listOf("خانه", "چت‌ها", "دوستان", "فروشگاه", "پروفایل")
private val features = listOf(
    "جست‌وجوی پیشرفته" to "🔎", "حالت روح" to "👤",
    "اتاق‌های عمومی" to "👥", "علایق مشترک" to "💜",
    "بازی دونفره" to "🎮", "دستیار هوش مصنوعی" to "✨",
    "دعوت دوستان" to "💌", "عضویت VIP" to "👑"
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Chatora() }
    }
}

@Composable
private fun Chatora() {
    val systemDark = isSystemInDarkTheme()
    var dark by rememberSaveable { mutableStateOf(systemDark) }
    val context = LocalContext.current
    val currentVersion = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName,0).versionName }.getOrNull()
    }
    val api = remember(context) { ChatApi(context) }
    val updates = remember(context) { ChatoraUpdates(context) }
    DisposableEffect(updates) { onDispose { updates.close() } }
    LaunchedEffect(updates) { updates.check(false) }
    DisposableEffect(api) { onDispose { api.dispose() } }
    var page by remember { mutableStateOf(if (api.signedIn) "خانه" else "خوش‌آمد") }
    var adult by remember { mutableStateOf(false) }
    var alias by remember { mutableStateOf("") }
    var rules by rememberSaveable { mutableStateOf(false) }
    var restoreCode by remember { mutableStateOf("") }
    var replaceCode by remember { mutableStateOf(false) }
    var profileAge by remember { mutableStateOf("") }
    var profileGender by remember { mutableStateOf("آقا") }
    var profileCity by remember { mutableStateOf("") }
    var profileInterests by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf("") }
    var reportReason by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    fun navigate(next: String) {
        if (page == "چت آنلاین" && next != page) { api.stop(); api.messages.clear(); draft=""; reportReason=""; confirm="" }
        api.clearError()
        page=next
    }
    var ghost by rememberSaveable { mutableStateOf(false) }
    var gender by rememberSaveable { mutableStateOf("همه") }
    var age by rememberSaveable { mutableStateOf("همه بزرگسالان") }
    var city by rememberSaveable { mutableStateOf("") }
    var interest by rememberSaveable { mutableStateOf("") }
    val effectiveAlias = api.userProfile?.optString("alias")?.ifBlank { alias } ?: alias
    LaunchedEffect(api) { api.refreshProfile() }
    LaunchedEffect(api.signedIn) {
        if (!api.signedIn && page !in listOf("خوش‌آمد","ثبت‌نام","ورود")) page="خوش‌آمد"
    }
    val onboard = page in listOf("خوش‌آمد","ثبت‌نام","ورود")
    BackHandler(enabled = page != "خانه" && page != "خوش‌آمد") {
        if (!api.registering) { restoreCode=""; navigate(if (onboard) "خوش‌آمد" else "خانه") }
    }
    val colors = if (dark) darkColorScheme(primary = Color(0xFFBDA9FF), secondary = Mint, background = Navy, surface = Color(0xFF211F38), onSurface = Ice)
        else lightColorScheme(primary = Purple, secondary = Color(0xFF007D6E), background = Ice, surface = Color.White, onSurface = Navy)
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            api.recoveryCode?.let { code ->
                var saved by remember(code) { mutableStateOf(false) }
                AlertDialog(
                    onDismissRequest = {},
                    properties = androidx.compose.ui.window.DialogProperties(dismissOnBackPress=false, dismissOnClickOutside=false,
                        securePolicy=androidx.compose.ui.window.SecureFlagPolicy.SecureOn),
                    title = { Text("کد بازیابی حساب") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("این کد را در جایی امن خارج از چتورا نگه دار. بعد از حذف برنامه یا تعویض گوشی، فقط با این کد می‌توانی به همین حساب برگردی. با کسی به اشتراک نگذار.")
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                SelectionContainer { Text(code.chunked(8).joinToString("-"), fontWeight=FontWeight.Bold) }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked=saved,onCheckedChange={saved=it})
                                Text("کد را ذخیره کردم")
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick={api.clearRecoveryCode()},enabled=saved){Text("ادامه")} }
                )
            }
            if (replaceCode) AlertDialog(
                onDismissRequest={replaceCode=false},
                title={Text("ساخت کد بازیابی جدید؟")},
                text={Text("اگر قبلاً کد بازیابی گرفتی، با ساخت کد جدید، کد قبلی دیگر کار نمی‌کند.")},
                confirmButton={TextButton(onClick={replaceCode=false;api.createRecoveryCode()}){Text("ساخت کد")}},
                dismissButton={TextButton(onClick={replaceCode=false}){Text("انصراف")}}
            )
            Scaffold(
                containerColor = colors.background,
                bottomBar = {
                    if (!onboard) NavigationBar(containerColor = colors.surface) {
                        tabs.forEachIndexed { index, tab ->
                            NavigationBarItem(selected = page == tab, onClick = { navigate(tab) },
                                icon = { Text(listOf("🏠","💬","👥","🛍️","👤")[index], fontSize = 23.sp) },
                                label = { Text(tab, fontSize = 10.sp) })
                        }
                    }
                }
            ) { inset ->
                Column(Modifier.fillMaxSize().padding(inset).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Image(painterResource(R.drawable.chatora_logo), contentDescription = "لوگوی چتورا", modifier = Modifier.size(44.dp))
                        Column(Modifier.weight(1f)) {
                            Text("چتورا", fontSize = 23.sp, fontWeight = FontWeight.Bold)
                            Text("CHATORA", fontSize = 11.sp, color = colors.primary)
                        }
                        if (!onboard) TextButton(onClick = { navigate("اعلان‌ها") }) { Text("اعلان‌ها") }
                        TextButton(onClick = { dark = !dark }) { Text(if (dark) "☀" else "☾", fontSize = 22.sp) }
                    }
                    if (updates.release != null || page == "پروفایل" || onboard) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (updates.release != null) Button(onClick = { updates.install() }, enabled = !updates.busy) { Text("نصب به‌روزرسانی") }
                            else TextButton(onClick = { updates.check(true) }, enabled = !updates.busy) { Text("بررسی به‌روزرسانی") }
                        }
                        if (updates.message.isNotBlank()) Text(updates.message, style = MaterialTheme.typography.bodySmall)
                    }
                    if (api.signedIn && !api.verified) {
                        Text("چت پس از تأیید سن فعال می‌شود.", color = colors.primary)
                        TextButton(onClick = { api.refreshProfile() }) { Text("بررسی وضعیت تأیید سن") }
                    }
                    if (api.error.isNotBlank()) Text(api.error, color = colors.error)
                    when (page) {
                        "خوش‌آمد" -> {
                            Column(Modifier.fillMaxWidth().padding(vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                                Image(painterResource(R.drawable.chatora_logo), "چتورا", Modifier.size(128.dp))
                                Text("هر چت، شروع یک داستان", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                Text("فضای گفت‌وگوی ناشناس برای بزرگسالان")
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = adult, onCheckedChange = { adult = it })
                                    Text("۱۸ سال یا بیشتر دارم")
                                }
                                Button(onClick = { page = "ثبت‌نام" }, enabled = adult, modifier = Modifier.fillMaxWidth()) { Text("ثبت‌نام بدون رمز") }
                                OutlinedButton(onClick = { navigate("ورود") }, modifier = Modifier.fillMaxWidth()) { Text("ورود به حساب قبلی") }
                                Text("این تأیید جایگزین احراز سن واقعی نیست.")
                            }
                        }
                        "ورود" -> {
                            Text("ورود به حساب قبلی", style = MaterialTheme.typography.headlineSmall)
                            Text("کد بازیابی‌ای را که موقع ثبت‌نام یا در پروفایل ذخیره کردی وارد کن.")
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                OutlinedTextField(restoreCode, { restoreCode=it.take(96) },
                                    label={ Text("کد بازیابی") }, singleLine=true,
                                    visualTransformation=PasswordVisualTransformation(),
                                    modifier=Modifier.fillMaxWidth(), enabled=!api.registering)
                            }
                            Button(onClick={api.restore(restoreCode){restoreCode="";page="خانه"}},
                                enabled=!api.registering && restoreCode.isNotBlank(),
                                modifier=Modifier.fillMaxWidth()) { Text(if(api.registering) "در حال ورود…" else "ورود") }
                            TextButton(onClick={restoreCode="";navigate("خوش‌آمد")},enabled=!api.registering) { Text("بازگشت") }
                        }
                        "ثبت‌نام" -> {
                            Text("ثبت‌نام", style = MaterialTheme.typography.headlineSmall)
                            Text("برای حفظ حریم خصوصی از نام مستعار استفاده کنید. برای شروع چت، سن شما باید جداگانه تأیید شود.")
                            OutlinedTextField(alias, { alias = it.take(24) }, label = { Text("نام مستعار") }, singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !api.registering)
                            OutlinedTextField(profileAge, { profileAge=it.take(3) }, label = { Text("سن (۱۸+)") }, singleLine=true, keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number), modifier=Modifier.fillMaxWidth(), enabled=!api.registering)
                            Text("جنسیت پروفایل")
                            Choices(listOf("آقا","خانم","دیگر"), profileGender) { if(!api.registering) profileGender=it }
                            OutlinedTextField(profileCity,{profileCity=it.take(40)},label={Text("شهر (اختیاری)")},modifier=Modifier.fillMaxWidth(),enabled=!api.registering)
                            OutlinedTextField(profileInterests,{profileInterests=it.take(160)},label={Text("علایق، جدا با ویرگول")},modifier=Modifier.fillMaxWidth(),enabled=!api.registering)
                            Text("اطلاعات خصوصی دیگران را منتشر نکنید. آزار، تهدید و محتوای غیرقانونی ممنوع است. در صورت مزاحمت، از گزارش یا مسدودسازی استفاده کنید.")
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = rules, onCheckedChange = { rules = it }, enabled = !api.registering)
                                Text("قوانین گفت‌وگو را می‌پذیرم")
                            }
                            val parsedAge=profileAge.map { it.digitToIntOrNull()?.toString() ?: it.toString() }.joinToString("").toIntOrNull()
                            Button(onClick = {
                                api.register(alias.trim(),parsedAge ?: 0,when(profileGender){"آقا"->"male";"خانم"->"female";else->"other"},profileCity,profileInterests,adult,rules) { page="خانه" }
                            }, enabled = adult && !api.registering && alias.isNotBlank() && rules && parsedAge!=null && parsedAge in 18..120, modifier = Modifier.fillMaxWidth()) {
                                Text(if(api.registering) "در حال ثبت‌نام…" else "ثبت‌نام و اتصال")
                            }
                        }
                        "خانه" -> {
                            Text(if (effectiveAlias.isBlank()) "خوش آمدید" else "سلام، " + effectiveAlias, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Purple, Color(0xFF30208C))), RoundedCornerShape(28.dp)).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("چت ناشناس", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                                Text("یه گفت‌وگو، یه دنیای تازه", color = Ice)
                                Button(onClick = { page = "جست‌وجوی پیشرفته" }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Purple), modifier = Modifier.fillMaxWidth()) { Text("شروع جست‌وجو") }
                            }
                            features.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    pair.forEach { (name, symbol) ->
                                        Card(onClick = { page = name }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(20.dp)) {
                                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Box(Modifier.size(51.dp).background(Brush.linearGradient(listOf(Purple.copy(alpha=.22f), Mint.copy(alpha=.21f))), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                                                    Text(symbol, fontSize = 25.sp)
                                                }
                                                Text(name, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        "جست‌وجوی پیشرفته", "علایق مشترک" -> {
                            Text("مخاطبت رو انتخاب کن", style = MaterialTheme.typography.headlineSmall)
                            Text("جنسیت مخاطب")
                            Choices(listOf("همه", "خانم", "آقا"), gender) { gender = it }
                            Text("محدوده سنی (۱۸+)")
                            Choices(listOf("همه بزرگسالان", "۱۸–۲۵", "۲۶–۳۵", "۳۶+"), age) { age = it }
                            OutlinedTextField(city, { city = it.take(40) }, label = { Text("شهر اختیاری") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(interest, { interest = it.take(60) }, label = { Text("علاقه مشترک") }, modifier = Modifier.fillMaxWidth())
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("حالت روح", Modifier.weight(1f)); Switch(ghost, { ghost = it })
                            }
                            Button(onClick = {
                                val bounds=when(age){"۱۸–۲۵"->18 to 25;"۲۶–۳۵"->26 to 35;"۳۶+"->36 to 120;else->18 to 120}
                                draft=""; reportReason=""; confirm=""
                                api.start(when(gender){"آقا"->"male";"خانم"->"female";else->"any"},bounds.first,bounds.second,city,interest,ghost)
                                page="چت آنلاین"
                            }, enabled=api.signedIn && api.verified, modifier = Modifier.fillMaxWidth()) { Text("شروع جست‌وجو") }
                        }
                        "حالت روح" -> {
                            Text("حالت روح", style = MaterialTheme.typography.headlineSmall)
                            Text("اطلاعات پروفایل برای مخاطب مخفی می‌ماند؛ کنترل سن و ایمنی همچنان لازم است.")
                            Row(verticalAlignment = Alignment.CenterVertically) { Text("انتخاب حالت روح", Modifier.weight(1f)); Switch(ghost, { ghost = it }) }
                            Button(onClick = { page = "جست‌وجوی پیشرفته" }) { Text("تنظیم جست‌وجو") }
                        }
                        "چت‌ها" -> {
                            Text("چت‌ها", style = MaterialTheme.typography.headlineSmall)
                            Text("مکالمات ناشناس در این نسخه پس از خروج ذخیره نمی‌شوند.")
                            Button(onClick = { navigate("جست‌وجوی پیشرفته") }) { Text("مکالمه جدید") }
                        }
                        "چت آنلاین" -> {
                            Text(if(api.peerAlias.isBlank()) "گفت‌وگو با ناشناس" else api.peerAlias, style=MaterialTheme.typography.headlineSmall)
                            Text(when(api.state){
                                "connecting"->"در حال اتصال به سرور…"
                                "waiting"->"در انتظار مخاطب سازگار…"
                                "matched"->"متصل به مخاطب"
                                "reported"->"گزارش ثبت شد و مخاطب مسدود شد."
                                "blocked"->"مخاطب مسدود شد."
                                "ended"->"مکالمه پایان یافت."
                                "disconnected"->"ارتباط قطع شد."
                                else->"اتصال فعال نیست."
                            },color=colors.primary)
                            if(api.state in listOf("connecting","waiting")) {
                                LinearProgressIndicator(Modifier.fillMaxWidth())
                                OutlinedButton(onClick={navigate("جست‌وجوی پیشرفته")}){Text("لغو جست‌وجو")}
                            }
                            if(api.messages.isNotEmpty()){
                                api.messages.forEach { line ->
                                    Row(Modifier.fillMaxWidth(),horizontalArrangement=if(line.mine) Arrangement.Start else Arrangement.End) {
                                        Surface(shape=RoundedCornerShape(16.dp),color=if(line.mine) colors.primaryContainer else colors.surfaceVariant,modifier=Modifier.widthIn(max=280.dp)){
                                            Text(line.text,Modifier.padding(12.dp),color=if(line.mine) colors.onPrimaryContainer else colors.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                            if(api.state=="matched") {
                                LaunchedEffect(api.sentCount) { if(api.sentCount>0) draft="" }
                                OutlinedTextField(draft,{draft=it.take(500)},label={Text("پیام")},modifier=Modifier.fillMaxWidth(),enabled=!api.actionPending)
                                Button(onClick={api.sendText(draft)},enabled=draft.isNotBlank()&&!api.actionPending,modifier=Modifier.fillMaxWidth()){Text("ارسال پیام")}
                                if(!ghost && api.peerAlias.isBlank()){
                                    TextButton(onClick={confirm=if(api.revealPending) "لغو نمایش" else "نمایش نام"},enabled=!api.actionPending){
                                        Text(if(api.revealPending) "لغو رضایت نمایش نام" else "درخواست نمایش نام مستعار")
                                    }
                                }
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                    OutlinedButton(onClick={confirm="گزارش"},enabled=!api.actionPending){Text("گزارش")}
                                    OutlinedButton(onClick={confirm="مسدودسازی"},enabled=!api.actionPending){Text("مسدودسازی")}
                                }
                                OutlinedButton(onClick={confirm="پایان"}){Text("پایان مکالمه")}
                            }
                            if(api.state !in listOf("matched","connecting","waiting")) {
                                Button(onClick={navigate("جست‌وجوی پیشرفته")}){Text("جست‌وجوی دوباره")}
                            }
                            if(confirm.isNotBlank()) {
                                AlertDialog(onDismissRequest={confirm="";reportReason=""},title={Text(confirm)},text={
                                    if(confirm=="گزارش") Column {
                                        Text("گزارش باعث پایان چت و مسدود شدن مخاطب می‌شود.")
                                        OutlinedTextField(reportReason,{reportReason=it.take(300)},label={Text("دلیل گزارش")})
                                    } else Text(when(confirm){
                                        "نمایش نام"->"در صورت رضایت هر دو طرف، فقط نام مستعار نمایش داده می‌شود."
                                        "لغو نمایش"->"رضایت نمایش نام را لغو می‌کنید؟"
                                        "مسدودسازی"->"این مخاطب دیگر به شما متصل نخواهد شد."
                                        else->"مکالمه را پایان می‌دهید؟"
                                    })
                                },confirmButton={TextButton(enabled=confirm!="گزارش"||reportReason.isNotBlank(),onClick={
                                    when(confirm){
                                        "گزارش"->api.report(reportReason)
                                        "مسدودسازی"->api.block()
                                        "نمایش نام"->api.reveal(true)
                                        "لغو نمایش"->api.reveal(false)
                                        "پایان"->navigate("جست‌وجوی پیشرفته")
                                    }
                                    confirm="";reportReason=""
                                }){Text("تأیید")}},dismissButton={TextButton(onClick={confirm="";reportReason=""}){Text("انصراف")}})
                            }
                        }
                        "پروفایل" -> {
                            Text("پروفایل", style = MaterialTheme.typography.headlineSmall)
                            currentVersion?.let { Text("نسخهٔ چتورا: " + it, style = MaterialTheme.typography.bodySmall) }
                            Text("نام مستعار: "+effectiveAlias)
                            Text("سن: "+(api.userProfile?.optString("age") ?: profileAge))
                            Text("تغییر پروفایل در این نسخه فعال نیست.")
                            Row(verticalAlignment = Alignment.CenterVertically) { Text("حالت تاریک", Modifier.weight(1f)); Switch(dark, { dark = it }) }
                            Text("قبل از حذف برنامه یا خروج، مطمئن شو کد بازیابی را بیرون از چتورا ذخیره کرده‌ای.")
                            OutlinedButton(onClick={replaceCode=true},enabled=!api.recovering){Text(if(api.recovering) "در حال ساخت…" else "ساخت کد بازیابی")}
                            OutlinedButton(onClick = { api.logout(); alias=""; adult=false; ghost=false; city=""; interest=""; rules=false; profileAge=""; profileCity=""; profileInterests=""; page="خوش‌آمد" }) { Text("خروج از نشست") }
                        }
                        "فروشگاه" -> {
                            Text("فروشگاه چتورا", style = MaterialTheme.typography.headlineSmall)
                            Text("سکه و اشتراک VIP پس از پیاده‌سازی پرداخت فعال می‌شوند.")
                            OutlinedButton(onClick = { page = "عضویت VIP" }) { Text("طرح عضویت VIP") }
                        }
                        else -> {
                            Text(page, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(when(page) {
                                "دوستان" -> "هنوز دوستی اضافه نشده است."
                                "اتاق‌های عمومی" -> "اتاق‌های موضوعی پس از راه‌اندازی نظارت و سرور فعال می‌شوند."
                                "بازی دونفره" -> "بازی‌های دونفره در مکالمه واقعی فعال خواهند شد."
                                "دستیار هوش مصنوعی" -> "پیشنهاد موضوع گفتگو؛ در این نسخه به هوش مصنوعی متصل نیست."
                                "دعوت دوستان" -> "پس از فعال‌سازی حساب، کد دعوت ایجاد می‌شود."
                                "عضویت VIP" -> "طرح اشتراک ویژه؛ خرید در نسخه نمایشی غیرفعال است."
                                "اعلان‌ها" -> "اعلان جدیدی وجود ندارد."
                                else -> "این قابلیت در مراحل بعدی توسعه به سرور متصل می‌شود."
                            })
                            OutlinedButton(onClick = { page = "خانه" }) { Text("بازگشت به خانه") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Choices(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    options.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { item ->
                FilterChip(selected = selected == item, onClick = { onSelect(item) }, label = { Text(item) })
            }
        }
    }
}
