package com.zero.profile001.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zero.profile001.data.LocalAppStore
import com.zero.profile001.ui.theme.LingqiColors as C

@Composable
fun HomeDashboard(
    onEnterManual: () -> Unit,
    onEnterRealtime: () -> Unit,
    onEnter3D: () -> Unit,
    onEnterCommunity: () -> Unit,
    onEnterProfile: () -> Unit,
    onEnterHistory: () -> Unit
) {
    val context = LocalContext.current
    val recent = remember(context) { LocalAppStore(context).getHistory().take(3) }
    Box(Modifier.fillMaxSize().background(C.Background), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 720.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Surface(color = C.Deep, shape = RoundedCornerShape(16.dp)) {
                    Icon(Icons.Default.ViewInAr, null, Modifier.padding(12.dp).size(26.dp), tint = Color.White)
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text("灵启解物", style = MaterialTheme.typography.titleLarge, color = C.Ink)
                    Text("读懂设备，让操作更简单", style = MaterialTheme.typography.bodySmall, color = C.Muted)
                }
                FilledTonalIconButton(onClick = onEnterProfile, colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Color.White)) {
                    Icon(Icons.Default.PersonOutline, "我的", tint = C.Ink)
                }
            }
            Surface(shape = RoundedCornerShape(28.dp), color = C.Deep) {
                Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(C.Deep, Color(0xFF21614F))))) {
                    ScanIllustration(Modifier.align(Alignment.TopEnd).padding(20.dp).size(88.dp))
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("看见 · 理解 · 操作", color = Color(0xFFB8DCCC), fontSize = 12.sp, letterSpacing = 2.sp)
                        Text("设备操作\n从容上手", color = Color.White, fontSize = 30.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth().padding(end = 64.dp))
                        Text("对准设备，结合说明书获取\n控件提示与操作指引。", color = Color(0xFFD5E9DF), fontSize = 14.sp, lineHeight = 22.sp)
                        Button(onClick = onEnterRealtime,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDDF1B7), contentColor = C.Deep),
                            shape = RoundedCornerShape(16.dp), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)) {
                            Icon(Icons.Default.CameraAlt, null, Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("立即体验", fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.width(14.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp))
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("探索工具", style = MaterialTheme.typography.titleMedium, color = C.Ink)
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if (maxWidth < 340.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            FeatureCard("01", "说明书解析与导入", "拍照或导入文件，整理设备知识。", Icons.Default.Description, C.Primary, C.Soft, Modifier.fillMaxWidth(), onEnterManual)
                            FeatureCard("02", "3D 建模讲解", "多角度拍摄，查看模型与操作位置。", Icons.Default.ViewInAr, C.Amber, C.Sand, Modifier.fillMaxWidth(), onEnter3D)
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            FeatureCard("01", "说明书解析与导入", "拍照或导入文件，整理设备知识。", Icons.Default.Description, C.Primary, C.Soft, Modifier.weight(1f), onEnterManual)
                            FeatureCard("02", "3D 建模讲解", "多角度拍摄，查看模型与操作位置。", Icons.Default.ViewInAr, C.Amber, C.Sand, Modifier.weight(1f), onEnter3D)
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("最近记录", style = MaterialTheme.typography.titleMedium, color = C.Ink, modifier = Modifier.weight(1f))
                    TextButton(onClick = onEnterHistory) { Text("查看全部"); Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.padding(start = 4.dp).size(16.dp)) }
                }
                if (recent.isEmpty()) {
                    Surface(onClick = onEnterManual, shape = RoundedCornerShape(22.dp), color = Color.White, border = BorderStroke(1.dp, C.Line)) {
                        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Icon(Icons.Default.History, null, tint = C.Primary, modifier = Modifier.size(28.dp))
                            Column(Modifier.weight(1f)) {
                                Text("从第一份说明书开始", style = MaterialTheme.typography.titleSmall, color = C.Ink)
                                Text("解析与建模记录会保存在这里", style = MaterialTheme.typography.bodySmall, color = C.Muted)
                            }
                        }
                    }
                } else {
                    Surface(shape = RoundedCornerShape(22.dp), color = Color.White, border = BorderStroke(1.dp, C.Line)) {
                        Column {
                            recent.forEachIndexed { index, item ->
                                Surface(onClick = onEnterHistory, color = Color.Transparent) {
                                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Icon(Icons.Default.History, null, tint = C.Primary, modifier = Modifier.size(22.dp))
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(item.title, color = C.Ink, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Text(item.timeText, color = C.Muted, style = MaterialTheme.typography.bodySmall)
                                        }
                                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = C.Muted, modifier = Modifier.size(18.dp))
                                    }
                                }
                                if (index < recent.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = C.Line)
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("把使用经验，也留下来。", color = C.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onEnterCommunity) { Text("本机交流"); Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.padding(start = 6.dp).size(16.dp)) }
            }
        }
    }
}

@Composable
private fun FeatureCard(number: String, title: String, subtitle: String, icon: ImageVector, accent: Color, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(24.dp), color = Color.White, border = BorderStroke(1.dp, C.Line)) {
        Column(Modifier.padding(18.dp).heightIn(min = 178.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Surface(color = tint, shape = RoundedCornerShape(14.dp)) { Icon(icon, null, Modifier.padding(12.dp).size(24.dp), tint = accent) }
                Spacer(Modifier.weight(1f))
                Text(number, color = C.Muted, fontSize = 12.sp)
            }
            Text(title, color = C.Ink, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, color = C.Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ScanIllustration(modifier: Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val c = Color(0xFFB5DCA2)
        val stroke = Stroke(width = 1.8.dp.toPx())
        val edge = s * .22f
        for (x in listOf(0f, s)) for (y in listOf(0f, s)) {
            val dx = if (x == 0f) edge else -edge
            val dy = if (y == 0f) edge else -edge
            drawPath(Path().apply { moveTo(x + dx, y); lineTo(x, y); lineTo(x, y + dy) }, c.copy(alpha = .45f), style = stroke)
        }
        val top = Offset(s * .5f, s * .2f)
        val left = Offset(s * .23f, s * .36f)
        val right = Offset(s * .77f, s * .36f)
        val center = Offset(s * .5f, s * .53f)
        drawPath(Path().apply { moveTo(top.x, top.y); lineTo(right.x, right.y); lineTo(right.x, s * .66f); lineTo(s * .5f, s * .82f); lineTo(left.x, s * .66f); lineTo(left.x, left.y); close() }, c.copy(alpha = .12f))
        drawLine(c, top, left, stroke.width); drawLine(c, top, right, stroke.width)
        drawLine(c, left, center, stroke.width); drawLine(c, right, center, stroke.width)
        drawLine(c, center, Offset(s * .5f, s * .82f), stroke.width)
        drawLine(c, left, Offset(left.x, s * .66f), stroke.width)
        drawLine(c, right, Offset(right.x, s * .66f), stroke.width)
        drawLine(c, Offset(left.x, s * .66f), Offset(s * .5f, s * .82f), stroke.width)
        drawLine(c, Offset(right.x, s * .66f), Offset(s * .5f, s * .82f), stroke.width)
    }
}
