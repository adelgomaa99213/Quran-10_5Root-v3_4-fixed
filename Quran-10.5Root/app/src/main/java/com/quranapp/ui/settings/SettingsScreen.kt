package com.quranapp.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import com.quranapp.ui.reader.ReaderViewModel
import com.quranapp.ui.reader.STROKE_LABELS
import com.quranapp.ui.reader.SurahBanner
import com.quranapp.ui.reader.FRAME_STYLES
import com.quranapp.ui.theme.Gold
import com.quranapp.ui.theme.GoldSoft

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: ReaderViewModel, onBack: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val hasMeanings by vm.hasMeanings.collectAsStateWithLifecycle()
    val dark = s.dark ?: isSystemInDarkTheme()
    val gharib = s.tafsirSource == "gharib" && hasMeanings
    val ctx = LocalContext.current
    val uri = LocalUriHandler.current
    val packCount by vm.audioPackCount.collectAsStateWithLifecycle()
    val packStatus by vm.audioImport.collectAsStateWithLifecycle()
    val pickPack = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) vm.importAudioPack(u)
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = { Text("الضبط", color = Gold) },
                    navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع", tint = Gold) } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
            }
        ) { pad ->
            Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
                Section("المظهر")
                Row(
                    Modifier.fillMaxWidth().clickable { vm.setDark(!dark) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("الوضع الليلي", Modifier.weight(1f), fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                    Switch(
                        checked = dark, onCheckedChange = { vm.setDark(it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = Gold)
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Gold.copy(alpha = 0.25f))

                Section("شكل إطار اسم السورة")
                FRAME_STYLES.forEachIndexed { i, fs ->
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(selected = s.frameStyle == i, role = Role.RadioButton) { vm.setFrameStyle(i) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = s.frameStyle == i, onClick = null,
                            colors = RadioButtonDefaults.colors(selectedColor = Gold, unselectedColor = GoldSoft)
                        )
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f)) {
                            SurahBanner(
                                name = "الفاتحة", meta = "${fs.label} • ٧ آيات", styleIndex = i,
                                height = 66.dp, titleSize = 22.sp, metaSize = 11.sp
                            )
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Gold.copy(alpha = 0.25f))

                Section("سماكة خط المصحف")
                STROKE_LABELS.forEachIndexed { i, label ->
                    SourceRow(label, if (i == 2) "الافتراضي — أوضح وأريح للعين" else "", selected = s.strokeLevel == i, enabled = true) {
                        vm.setStroke(i)
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Gold.copy(alpha = 0.25f))

                Section("القراءة")
                Row(
                    Modifier.fillMaxWidth().clickable { vm.setKeepScreenOn(!s.keepScreenOn) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("إبقاء الشاشة مضاءة أثناء القراءة والاستماع", Modifier.weight(1f), fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                    Switch(
                        checked = s.keepScreenOn, onCheckedChange = { vm.setKeepScreenOn(it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = Gold)
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Gold.copy(alpha = 0.25f))

                Section("عند الضغط المطوّل على الآية أو الكلمة")
                SourceRow(
                    "التفسير الميسر", "يعرض تفسير الآية (مجمع الملك فهد)",
                    selected = !gharib, enabled = true
                ) { vm.setTafsirSource("muyassar") }
                SourceRow(
                    "غريب القرآن",
                    if (hasMeanings) "معاني الكلمات المفردة: تظهر الكلمة مسطّرة، وبالنقر يظهر معناها"
                    else "غير متوفر حالياً — أضف ملف meanings.json إلى مجلد assets",
                    selected = gharib, enabled = hasMeanings
                ) { vm.setTafsirSource("gharib") }
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Gold.copy(alpha = 0.25f))

                Section("التلاوة (الصوت)")
                Text(
                    if (packCount > 0) "الصوت المثبّت: $packCount ملفاً" else "لا يوجد صوت مثبّت — حمّل حزمة الصوت (ZIP) ثم استوردها هنا",
                    fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface
                )
                if (packStatus != null) Text(packStatus!!, fontSize = 13.sp, color = GoldSoft)
                Row(
                    Modifier.fillMaxWidth().clickable { pickPack.launch(arrayOf("*/*")) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("استيراد حزمة الصوت (ملف ZIP)", Modifier.weight(1f), fontSize = 17.sp, color = Gold, fontWeight = FontWeight.Bold)
                }
                if (packCount > 0) Row(
                    Modifier.fillMaxWidth().clickable { vm.deleteAudioPack() }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("حذف الصوت المثبّت", Modifier.weight(1f), fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Gold.copy(alpha = 0.25f))

                Section("المساعدة")
                Row(
                    Modifier.fillMaxWidth().clickable {
                        vm.setTutorialSeen(false)
                        Toast.makeText(ctx, "سيظهر الشرح عند فتح أي سورة", Toast.LENGTH_SHORT).show()
                    }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("إعادة عرض شرح التطبيق بالأسهم", Modifier.weight(1f), fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Gold.copy(alpha = 0.25f))

                Row(
                    Modifier.fillMaxWidth().clickable {
                        runCatching { uri.openUri("https://adelgomaasaad.lovable.app/") }
                    }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("مزيد من تطبيقات المطور", Modifier.weight(1f), fontSize = 17.sp, color = Gold, fontWeight = FontWeight.Bold)
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Gold.copy(alpha = 0.25f))

                Section("عن التطبيق")
                Text(
                    "نص المصحف والتفسير الميسر (مجمع الملك فهد): مشروع تنزيل Tanzil — tanzil.net. يعمل التطبيق بدون إنترنت.",
                    fontSize = 14.sp, lineHeight = 24.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
private fun Section(t: String) {
    Text(t, Modifier.padding(top = 8.dp, bottom = 4.dp), color = Gold, fontWeight = FontWeight.Bold, fontSize = 16.sp)
}

@Composable
private fun SourceRow(title: String, sub: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val alpha = if (enabled) 1f else 0.45f
    Row(
        Modifier.fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected, onClick = null, enabled = enabled,
            colors = RadioButtonDefaults.colors(selectedColor = Gold, unselectedColor = GoldSoft)
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha))
            if (sub.isNotEmpty()) Text(sub, fontSize = 13.sp, color = GoldSoft.copy(alpha = alpha))
        }
    }
}
