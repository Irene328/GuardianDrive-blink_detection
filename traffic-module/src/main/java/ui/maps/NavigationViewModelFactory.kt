// 檔案：NavigationViewModelFactory.kt (修正版)
package com.example.traffic

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.google.android.gms.location.FusedLocationProviderClient

class NavigationViewModelFactory(
    private val context: Context,
    private val fusedLocationClient: FusedLocationProviderClient
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MapsViewModel::class.java)) {
            // 修正：使用 MapsViewModel 而非不存在的 EnhancedNavigationViewModel
            return MapsViewModel(
                context,
                fusedLocationClient
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}