package com.quranapp.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quranapp.ui.theme.Gold
import com.quranapp.ui.theme.GoldSoft

const val MIN_FONT_UNIT = 20
const val MAX_FONT_UNIT = 80

/** سماكة الحروف (بوحدة em): كلما زادت صار الخط أوضح وأثقل. */
val STROKE_LEVELS = floatArrayOf(0.03f, 0.05f, 0.07f, 0.09f)
val STROKE_LABELS = listOf("عادي", "متوسط", "سميك", "سميك جداً")

/** نافذة اختيار حجم الخط: من 20 إلى 80 وحدة بخطوة 2 (Radio Buttons) مع إبراز الخيار الحالي بالذهبي. */
@Composable
fun FontSizeDialog(
    current: Int, stroke: Int, onStroke: (Int) -> Unit, onSelect: (Int) -> Unit, onDismiss: () -> Unit,
) {
    val sizes = remember { (MIN_FONT_UNIT..MAX_FONT_UNIT step 2).toList() }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (sizes.indexOf(current) - 2).coerceAtLeast(0)
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("حجم الخط", color = Gold, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("سماكة الخط", color = GoldSoft, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    STROKE_LABELS.forEachIndexed { i, label ->
                        val sel = i == stroke
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                .background(if (sel) Gold else Gold.copy(alpha = 0.15f))
                                .clickable { onStroke(i) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                label, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                                color = if (sel) Color.Black else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Gold.copy(alpha = 0.3f))
                Text("حجم الخط", color = GoldSoft, fontSize = 13.sp)
            LazyColumn(state = listState, modifier = Modifier.heightIn(max = 280.dp)) {
                items(sizes) { size ->
                    val selected = size == current
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(selected = selected, role = Role.RadioButton) { onSelect(size) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected, onClick = null,
                            colors = RadioButtonDefaults.colors(
                                selectedColor = Gold, unselectedColor = GoldSoft.copy(alpha = 0.6f)
                            )
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "$size", fontSize = 18.sp,
                            color = if (selected) Gold else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                    HorizontalDivider(color = Gold.copy(alpha = 0.15f))
                }
            }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = Gold) } }
    )
}
