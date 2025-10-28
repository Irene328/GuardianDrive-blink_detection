// 檔案：components/EnhancedLocationInputComponents.kt
package com.example.traffic.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.traffic.geocoding.LocationSearchResult
import com.example.traffic.MapsUiState

// === 增強的地點輸入對話框 ===
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancedLocationInputDialog(
    uiState: MapsUiState,
    onOriginTextChange: (String) -> Unit,
    onDestinationTextChange: (String) -> Unit,
    onOriginSelected: (LocationSearchResult) -> Unit,
    onDestinationSelected: (LocationSearchResult) -> Unit,
    onUseCurrentLocation: () -> Unit,
    onDismiss: () -> Unit,
    onPlanRoute: () -> Unit,
    onClearOriginSuggestions: () -> Unit,
    onClearDestinationSuggestions: () -> Unit,
    modifier: Modifier = Modifier
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 標題列
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "設定路線",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )

                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "關閉")
                    }
                }

                // 起點輸入區域
                SmartLocationInput(
                    label = "起點",
                    value = uiState.originText,
                    onValueChange = onOriginTextChange,
                    suggestions = uiState.originSuggestions,
                    showSuggestions = uiState.showOriginSuggestions,
                    onSuggestionSelected = onOriginSelected,
                    onClearSuggestions = onClearOriginSuggestions,
                    isSearching = uiState.isSearching,
                    leadingIcon = Icons.Default.RadioButtonChecked,
                    trailingContent = {
                        IconButton(
                            onClick = onUseCurrentLocation,
                            enabled = !uiState.isPlanning
                        ) {
                            Icon(
                                Icons.Default.MyLocation,
                                contentDescription = "使用目前位置",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    enabled = !uiState.isPlanning
                )

                // 目的地輸入區域
                SmartLocationInput(
                    label = "目的地",
                    value = uiState.destinationText,
                    onValueChange = onDestinationTextChange,
                    suggestions = uiState.destinationSuggestions,
                    showSuggestions = uiState.showDestinationSuggestions,
                    onSuggestionSelected = onDestinationSelected,
                    onClearSuggestions = onClearDestinationSuggestions,
                    isSearching = uiState.isSearching,
                    leadingIcon = Icons.Default.LocationOn,
                    enabled = !uiState.isPlanning
                )

                // 錯誤訊息
                if (uiState.searchError != null) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Error,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = uiState.searchError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                // 底部按鈕
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        enabled = !uiState.isPlanning
                    ) {
                        Text("取消")
                    }

                    Button(
                        onClick = onPlanRoute,
                        modifier = Modifier.weight(1f),
                        enabled = !uiState.isPlanning &&
                                uiState.originText.isNotBlank() &&
                                uiState.destinationText.isNotBlank()
                    ) {
                        if (uiState.isPlanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("規劃中...")
                        } else {
                            Icon(Icons.Default.Route, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("開始規劃")
                        }
                    }
                }
            }
        }
    }
}

// === 智慧地點輸入組件 ===
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartLocationInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    suggestions: List<LocationSearchResult>,
    showSuggestions: Boolean,
    onSuggestionSelected: (LocationSearchResult) -> Unit,
    onClearSuggestions: () -> Unit,
    isSearching: Boolean,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector,
    trailingContent: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    var isFocused by remember { mutableStateOf(false) }
    val keyboardController = LocalSoftwareKeyboardController.current

    Column(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            leadingIcon = {
                Icon(leadingIcon, contentDescription = null)
            },
            trailingIcon = {
                Row {
                    if (isSearching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    }
                    trailingContent?.invoke()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged { focusState ->
                    isFocused = focusState.isFocused
                },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Search
            ),
            keyboardActions = KeyboardActions(
                onSearch = {
                    keyboardController?.hide()
                }
            )
        )

        // 建議列表
        if (showSuggestions && suggestions.isNotEmpty() && isFocused) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                shape = RoundedCornerShape(
                    topStart = 0.dp,
                    topEnd = 0.dp,
                    bottomStart = 8.dp,
                    bottomEnd = 8.dp
                )
            ) {
                LazyColumn {
                    items(suggestions) { suggestion ->
                        LocationSuggestionItem(
                            suggestion = suggestion,
                            onSelected = {
                                onSuggestionSelected(suggestion)
                                onClearSuggestions()
                                keyboardController?.hide()
                            }
                        )
                    }
                }
            }
        }
    }
}

// === 地點建議項目 ===
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationSuggestionItem(
    suggestion: LocationSearchResult,
    onSelected: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onSelected,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = when {
                    suggestion.name.contains("車站", ignoreCase = true) -> Icons.Default.Train
                    suggestion.name.contains("機場", ignoreCase = true) -> Icons.Default.Flight
                    suggestion.name.contains("醫院", ignoreCase = true) -> Icons.Default.LocalHospital
                    suggestion.name.contains("大學", ignoreCase = true) ||
                            suggestion.name.contains("學校", ignoreCase = true) -> Icons.Default.School
                    suggestion.name.contains("市政府", ignoreCase = true) -> Icons.Default.LocationCity
                    else -> Icons.Default.Place
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = suggestion.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = suggestion.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 顯示是否來自快取
            if (suggestion.isFromCache) {
                Icon(
                    imageVector = Icons.Default.Cached,
                    contentDescription = "快取",
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

// === 簡化的路線輸入面板（用於主畫面）===
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickRouteInputPanel(
    uiState: MapsUiState,
    onShowFullInput: () -> Unit,
    onQuickSearch: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var quickSearchText by remember { mutableStateOf("") }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "快速路線",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            // 快速搜尋輸入
            OutlinedTextField(
                value = quickSearchText,
                onValueChange = { quickSearchText = it },
                placeholder = { Text("輸入目的地...") },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (quickSearchText.isNotBlank()) {
                        IconButton(
                            onClick = {
                                onQuickSearch(quickSearchText)
                                quickSearchText = ""
                            }
                        ) {
                            Icon(
                                Icons.Default.ArrowForward,
                                contentDescription = "搜尋",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (quickSearchText.isNotBlank()) {
                            onQuickSearch(quickSearchText)
                            quickSearchText = ""
                        }
                    }
                )
            )

            // 快速按鈕
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onShowFullInput,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Route, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("詳細規劃")
                }

                OutlinedButton(
                    onClick = { onQuickSearch("長庚大學") },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("到長庚")
                }
            }

            // 目前位置資訊
            if (uiState.currentLocation != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.MyLocation,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "目前位置：桃園市",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// === 地址驗證指示器 ===
@Composable
fun AddressValidationIndicator(
    isValid: Boolean,
    isValidating: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        when {
            isValidating -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "驗證中...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            isValid -> {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = Color(0xFF4CAF50),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "地址有效",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF4CAF50)
                )
            }
            else -> {
                Icon(
                    Icons.Default.Error,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "請輸入有效地址",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}