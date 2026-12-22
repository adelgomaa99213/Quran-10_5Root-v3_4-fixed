package com.quranapp.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quranapp.data.MutGroup
import com.quranapp.data.QuranMarks
import com.quranapp.ui.reader.ReaderViewModel
import com.quranapp.ui.theme.Gold
import com.quranapp.ui.theme.GoldSoft
import com.quranapp.ui.theme.LocalQuranFont

/** المتشابهات: آيات تتكرر حرفياً في المصحف (محسوبة من نص المصحف نفسه). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MutashabihatScreen(vm: ReaderViewModel, onBack: () -> Unit, onOpen: (Int, Int?) -> Unit) {
    val groups by vm.mutGroups.collectAsStateWithLifecycle()
    val loaded by vm.mutLoaded.collectAsStateWithLifecycle()
    val index by vm.index.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<MutGroup?>(null) }
    LaunchedEffect(Unit) { vm.loadMut() }
    fun nameOf(s: Int) = index.firstOrNull { it.number == s }?.name ?: ""

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = { Text("المتشابهات", color = Gold) },
                    navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع", tint = Gold) } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
            }
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                if (!loaded) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center), color = Gold)
                } else if (groups.isEmpty()) {
                    Text(
                        "لا توجد بيانات (mutashabihat.json غير موجود)", Modifier.align(Alignment.Center).padding(24.dp),
                        textAlign = TextAlign.Center, color = GoldSoft
                    )
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text("آيات تتكرر حرفياً في المصحف — اضغط على الآية لعرض مواضعها", fontSize = 13.sp, color = GoldSoft)
                        }
                        itemsIndexed(groups) { i, g ->
                            Card(
                                onClick = { selected = g }, modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, Gold.copy(alpha = 0.5f))
                            ) {
                                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(38.dp).border(1.5.dp, Gold, CircleShape), contentAlignment = Alignment.Center) {
                                        Text(QuranMarks.ar(i + 1), color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        g.text, Modifier.weight(1f), fontFamily = LocalQuranFont.current, fontSize = 20.sp,
                                        lineHeight = 36.sp, maxLines = 3, color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(QuranMarks.ar(g.positions.size), color = Gold, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                                        Text("موضعاً", color = GoldSoft, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        selected?.let { g ->
            ModalBottomSheet(onDismissRequest = { selected = null }) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding()) {
                    Text(
                        g.text, Modifier.fillMaxWidth(), fontFamily = LocalQuranFont.current, fontSize = 24.sp,
                        lineHeight = 42.sp, textAlign = TextAlign.Center, color = Gold
                    )
                    Text(
                        "مواضع التكرار: ${QuranMarks.ar(g.positions.size)}", Modifier.padding(vertical = 8.dp),
                        color = GoldSoft, fontSize = 13.sp
                    )
                    g.positions.forEach { (s, a) ->
                        HorizontalDivider(color = Gold.copy(alpha = 0.2f))
                        Row(
                            Modifier.fillMaxWidth().clickable { selected = null; onOpen(s, a) }.padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("سورة ${nameOf(s)} · الآية ${QuranMarks.ar(a)}", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                            Text("الجزء ${QuranMarks.ar(QuranMarks.juzOf(s, a))}", color = GoldSoft, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

/** البحث الشامل في المصحف بتجاهل التشكيل. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(vm: ReaderViewModel, onBack: () -> Unit, onOpen: (Int, Int?) -> Unit) {
    val q by vm.searchQuery.collectAsStateWithLifecycle()
    val res by vm.searchResult.collectAsStateWithLifecycle()

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = { Text("البحث الشامل", color = Gold) },
                    navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع", tint = Gold) } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
            }
        ) { pad ->
            Column(Modifier.padding(pad).fillMaxSize()) {
                OutlinedTextField(
                    value = q, onValueChange = vm::setSearchText, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    placeholder = { Text("اكتب كلمة أو جزءاً من آية (بدون تشكيل)") },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = Gold) },
                    trailingIcon = {
                        if (q.isNotEmpty()) IconButton({ vm.setSearchText("") }) { Icon(Icons.Default.Close, "مسح", tint = Gold) }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Gold, unfocusedBorderColor = GoldSoft.copy(alpha = 0.5f), cursorColor = Gold
                    )
                )
                val r = res
                when {
                    q.trim().length < 2 -> Text(
                        "اكتب حرفين على الأقل. يتجاهل البحث التشكيل ويوحّد الألف والياء والتاء المربوطة.",
                        Modifier.padding(horizontal = 24.dp), color = GoldSoft, fontSize = 13.sp, lineHeight = 22.sp
                    )
                    r == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Gold)
                    }
                    r.total == 0 -> Text("لا توجد نتائج", Modifier.fillMaxWidth().padding(32.dp), textAlign = TextAlign.Center, color = GoldSoft)
                    else -> {
                        Text(
                            "عدد النتائج: ${QuranMarks.ar(r.total)}" +
                                if (r.total > r.hits.size) " (عرض أول ${QuranMarks.ar(r.hits.size)})" else "",
                            Modifier.padding(horizontal = 24.dp, vertical = 4.dp), color = Gold, fontWeight = FontWeight.Bold
                        )
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
                            items(r.hits, key = { "${it.surah}:${it.ayah}" }) { h ->
                                Column(Modifier.fillMaxWidth().clickable { onOpen(h.surah, h.ayah) }.padding(vertical = 10.dp)) {
                                    Text("سورة ${h.surahName} · الآية ${QuranMarks.ar(h.ayah)}", color = Gold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(
                                        h.text, fontFamily = LocalQuranFont.current, fontSize = 22.sp, lineHeight = 40.sp,
                                        textAlign = TextAlign.Justify, color = MaterialTheme.colorScheme.onSurface
                                    )
                                    HorizontalDivider(Modifier.padding(top = 10.dp), color = Gold.copy(alpha = 0.2f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
