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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Purple = Color(0xFF6C3BFF)
private val Mint = Color(0xFF00D9B5)
private val Navy = Color(0xFF121225)
private val Ice = Color(0xFFF5F5FF)
private val tabs = listOf("خانه", "چت‌ها", "دوستان", "فروشگاه", "پروفایل")
private val features = listOf(
    "جست‌وجوی پیشرفته" to "⌕", "حالت روح" to "◉",
    "اتاق‌های عمومی" to "♧", "علایق مشترک" to "♡",
    "بازی دونفره" to "◇", "دستیار هوش مصنوعی" to "✦",
    "دعوت دوستان" to "＋", "عضویت VIP" to "♛"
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
    var page by rememberSaveable { mutableStateOf("خوش‌آمد") }
    var adult by rememberSaveable { mutableStateOf(false) }
    var alias by rememberSaveable { mutableStateOf("") }
    var ghost by rememberSaveable { mutableStateOf(false) }
    var gender by rememberSaveable { mutableStateOf("همه") }
    var age by rememberSaveable { mutableStateOf("همه بزرگسالان") }
    var city by rememberSaveable { mutableStateOf("") }
    var interest by rememberSaveable { mutableStateOf("") }
    val onboard = page == "خوش‌آمد" || page == "ثبت‌نام"
    BackHandler(enabled = page != "خانه" && page != "خوش‌آمد") {
        page = if (page == "ثبت‌نام") "خوش‌آمد" else "خانه"
    }
    val colors = if (dark) darkColorScheme(primary = Color(0xFFBDA9FF), secondary = Mint, background = Navy, surface = Color(0xFF211F38), onSurface = Ice)
        else lightColorScheme(primary = Purple, secondary = Color(0xFF007D6E), background = Ice, surface = Color.White, onSurface = Navy)
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Scaffold(
                containerColor = colors.background,
                bottomBar = {
                    if (!onboard) NavigationBar(containerColor = colors.surface) {
                        tabs.forEachIndexed { index, tab ->
                            NavigationBarItem(selected = page == tab, onClick = { page = tab },
                                icon = { Text(listOf("⌂","▤","♧","◇","◉")[index], fontSize = 23.sp) },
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
                        if (!onboard) TextButton(onClick = { page = "اعلان‌ها" }) { Text("اعلان‌ها") }
                        TextButton(onClick = { dark = !dark }) { Text(if (dark) "☀" else "☾", fontSize = 22.sp) }
                    }
                    Text("نسخه نمایشی · بدون اتصال به سرور", style = MaterialTheme.typography.labelMedium, color = colors.primary)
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
                                Button(onClick = { page = "ثبت‌نام" }, enabled = adult, modifier = Modifier.fillMaxWidth()) { Text("ورود به پیش‌نمایش") }
                                Text("این تأیید جایگزین احراز سن واقعی نیست.")
                            }
                        }
                        "ثبت‌نام" -> {
                            Text("پروفایل آزمایشی", style = MaterialTheme.typography.headlineSmall)
                            OutlinedTextField(alias, { alias = it.take(24) }, label = { Text("نام مستعار آزمایشی") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Text("اطلاعات واقعی وارد نکنید. این فرم حساب کاربری نمی‌سازد.")
                            Button(onClick = { page = "خانه" }, enabled = alias.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("ادامه") }
                        }
                        "خانه" -> {
                            Text("سلام، " + alias, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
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
                                                Text(symbol, fontSize = 28.sp, color = colors.primary)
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
                            Button(onClick = { page = "پیش‌نمایش چت" }, modifier = Modifier.fillMaxWidth()) { Text("مشاهده طرح چت") }
                        }
                        "حالت روح" -> {
                            Text("حالت روح", style = MaterialTheme.typography.headlineSmall)
                            Text("اطلاعات پروفایل برای مخاطب مخفی می‌ماند؛ کنترل سن و ایمنی همچنان لازم است.")
                            Row(verticalAlignment = Alignment.CenterVertically) { Text("انتخاب حالت روح", Modifier.weight(1f)); Switch(ghost, { ghost = it }) }
                            Button(onClick = { page = "جست‌وجوی پیشرفته" }) { Text("تنظیم جست‌وجو") }
                        }
                        "چت‌ها" -> {
                            Text("چت‌ها", style = MaterialTheme.typography.headlineSmall)
                            Text("هنوز مکالمه‌ای وجود ندارد.")
                            Button(onClick = { page = "پیش‌نمایش چت" }) { Text("طرح محیط گفتگو") }
                        }
                        "پیش‌نمایش چت" -> {
                            Text("ناشناس · قطع اتصال", style = MaterialTheme.typography.headlineSmall)
                            Text("این صفحه فقط طرح رابط است. هیچ مخاطبی متصل نیست.")
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("پیام‌های مکالمه اینجا ظاهر می‌شوند.")
                                    OutlinedTextField("", {}, enabled = false, label = { Text("پیام بنویسید…") }, modifier = Modifier.fillMaxWidth())
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = {}, enabled = false) { Text("تصویر") }
                                        OutlinedButton(onClick = {}, enabled = false) { Text("ویس") }
                                        Button(onClick = {}, enabled = false) { Text("ارسال") }
                                    }
                                }
                            }
                            Text("گزارش، مسدودسازی و کشف هویت دوطرفه پس از اتصال واقعی فعال می‌شوند.")
                            OutlinedButton(onClick = { page = "خانه" }) { Text("خروج از پیش‌نمایش") }
                        }
                        "پروفایل" -> {
                            Text("پروفایل", style = MaterialTheme.typography.headlineSmall)
                            OutlinedTextField(alias, { alias = it.take(24) }, label = { Text("نام مستعار آزمایشی") }, modifier = Modifier.fillMaxWidth())
                            Row(verticalAlignment = Alignment.CenterVertically) { Text("حالت تاریک", Modifier.weight(1f)); Switch(dark, { dark = it }) }
                            Text("امنیت: هیچ حساب یا داده‌ای به سرور ارسال نمی‌شود.")
                            OutlinedButton(onClick = { alias = ""; adult = false; ghost = false; city = ""; interest = ""; page = "خوش‌آمد" }) { Text("پاک کردن پیش‌نمایش و خروج") }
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
