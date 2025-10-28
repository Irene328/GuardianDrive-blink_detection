// 檔案：navigation/NavigationUi.kt (修正版)
package com.example.traffic.navigation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.example.traffic.routing.*
import com.example.traffic.TrafficEventWithDistance
import com.example.traffic.MapsUiState

// === 路線輸入面板 ===
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteInputPanel(
    uiState: MapsUiState,
    onOriginTextChange: (String) -> Unit,
    onDestinationTextChange: (String) -> Unit,
    onSetOriginToCurrentLocation: () -> Unit,
    onPlanRoute: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "路線規劃",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // 起點輸入
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = uiState.originText,
                    onValueChange = onOriginTextChange,
                    label = { Text("起點") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    enabled = !uiState.isPlanning
                )

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(onClick = onSetOriginToCurrentLocation) {
                    Icon(Icons.Default.MyLocation, contentDescription = "目前位置")
                }
            }

            // 終點輸入
            OutlinedTextField(
                value = uiState.destinationText,
                onValueChange = onDestinationTextChange,
                label = { Text("終點") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !uiState.isPlanning
            )

            // 規劃按鈕
            Button(
                onClick = onPlanRoute,
                modifier = Modifier.fillMaxWidth(),
                enabled = !uiState.isPlanning &&
                        uiState.originText.isNotBlank() &&
                        uiState.destinationText.isNotBlank()
            ) {
                if (uiState.isPlanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("規劃中...")
                } else {
                    Text("開始規劃路線")
                }
            }
        }
    }
}

// === 桃園專用路線輸入面板 ===
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaoyuanRouteInputPanel(
    uiState: MapsUiState,
    onOriginTextChange: (String) -> Unit,
    onDestinationTextChange: (String) -> Unit,
    onSetOriginToCurrentLocation: () -> Unit,
    onPlanRoute: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 標題
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.LocationCity,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "桃園市路況導航",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            // 起點輸入（預設為桃園）
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = uiState.originText.ifBlank { "桃園市中心" },
                    onValueChange = onOriginTextChange,
                    label = { Text("起點") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    enabled = !uiState.isPlanning,
                    leadingIcon = {
                        Icon(Icons.Default.RadioButtonChecked, contentDescription = null)
                    }
                )

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(
                    onClick = onSetOriginToCurrentLocation,
                    enabled = !uiState.isPlanning
                ) {
                    Icon(
                        Icons.Default.MyLocation,
                        contentDescription = "設為目前位置",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // 終點輸入
            OutlinedTextField(
                value = uiState.destinationText,
                onValueChange = onDestinationTextChange,
                label = { Text("目的地") },
                placeholder = { Text("請輸入桃園市內目的地...") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !uiState.isPlanning,
                leadingIcon = {
                    Icon(Icons.Default.LocationOn, contentDescription = null)
                }
            )

            // 規劃按鈕
            Button(
                onClick = onPlanRoute,
                modifier = Modifier.fillMaxWidth(),
                enabled = !uiState.isPlanning &&
                        uiState.destinationText.isNotBlank()
            ) {
                if (uiState.isPlanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("分析路況中...")
                } else {
                    Icon(Icons.Default.Route, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("智慧路線規劃")
                }
            }

            // 提示資訊
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "系統將分析桃園地區即時交通狀況",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// === 導航面板 ===
@Composable
fun NavigationPanel(
    uiState: MapsUiState,
    onStopNavigation: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "導航中",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                IconButton(onClick = onStopNavigation) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = "停止導航",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 顯示基本資訊，即使沒有這些屬性也不會出錯
            Text(
                text = "導航進行中",
                style = MaterialTheme.typography.bodyMedium
            )

            // 如果有交通事件，顯示警告
            if (uiState.nearbyEvents.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFFFFF3E0)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = Color(0xFFFF9800),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "附近有 ${uiState.nearbyEvents.size} 個交通事件",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFF9800)
                        )
                    }
                }
            }
        }
    }
}

// === 路線選擇對話框 ===
@Composable
fun RouteOptionsDialog(
    routes: List<Route>,
    trafficEventsOnRoute: List<TrafficEventOnRoute>,
    onRouteSelected: (Route) -> Unit,
    onDismiss: () -> Unit,
    onStartNavigation: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = "選擇路線",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "基於桃園地區即時交通狀況",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 路線選項
                routes.take(3).forEachIndexed { index, route ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        onClick = { onRouteSelected(route) },
                        colors = if (index == 0) {
                            CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        } else {
                            CardDefaults.cardColors()
                        }
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (index == 0) "推薦路線" else "路線 ${index + 1}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )

                                if (route.hasTrafficEvents) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = "有交通事件",
                                        tint = Color(0xFFFF9800),
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "暢通",
                                        tint = Color(0xFF4CAF50),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = route.summary,
                                style = MaterialTheme.typography.bodyMedium
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "距離: ${formatDistance(route.totalDistance)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = "時間: ${formatDuration(route.totalDuration)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }

                            // 顯示交通事件數量
                            if (route.hasTrafficEvents) {
                                Text(
                                    text = "⚠️ ${route.affectedEvents.size} 個交通事件",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFFF9800)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("取消")
                    }

                    Button(
                        onClick = onStartNavigation,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("開始導航")
                    }
                }
            }
        }
    }
}

// === 重新路由對話框 ===
@Composable
fun RerouteDialog(
    alternativeRoute: Route,
    timeSaved: Int,
    trafficEventsOnRoute: List<TrafficEventOnRoute>,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    Dialog(onDismissRequest = onDecline) {
        Card(
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Route,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "發現更快路線！",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "可節省約 $timeSaved 分鐘",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                if (trafficEventsOnRoute.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "此路線避開了 ${trafficEventsOnRoute.size} 個交通事件",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDecline,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("繼續原路線")
                    }

                    Button(
                        onClick = onAccept,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("使用新路線")
                    }
                }
            }
        }
    }
}

// === 工具函數 ===
private fun formatDistance(meters: Int): String {
    return if (meters >= 1000) {
        "${String.format("%.1f", meters / 1000.0)} km"
    } else {
        "$meters m"
    }
}

private fun formatDuration(seconds: Int): String {
    val minutes = seconds / 60
    return if (minutes >= 60) {
        "${minutes / 60}h ${minutes % 60}m"
    } else {
        "${minutes}m"
    }
}