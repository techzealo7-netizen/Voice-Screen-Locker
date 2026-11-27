package com.voicelocker.app.ui.screens.language

import android.app.Activity
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.voicelocker.ads.AdLoadingDialog
import com.voicelocker.ads.AdManager
import com.voicelocker.ads.AppNativeAdView
import com.voicelocker.ads.InterstitialAdManager
import com.voicelocker.ads.RemoteConfigManager
import com.voicelocker.app.data.local.Store
import com.voicelocker.app.data.model.languages
import com.voicelocker.app.ui.components.AppButton
import com.voicelocker.app.ui.theme.Blue
import com.voicelocker.app.ui.theme.InterFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageScreen(
    onBack: (() -> Unit)? = null,
    onConfirm: (String) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val c = MaterialTheme.colorScheme

    var selectedLang by remember { mutableStateOf(Store.language) }
    var searchQuery by remember { mutableStateOf("") }
    var loadingAd by remember { mutableStateOf(false) }

    val filteredLanguages = remember(searchQuery) {
        if (searchQuery.isBlank()) languages
        else languages.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }

    LaunchedEffect(Unit) {
        if (onBack == null && !RemoteConfigManager.isLanguageScreenEnabled()) {
            onConfirm(Store.language)
            return@LaunchedEffect
        }
        // Preload fresh interstitial ad at screen launch if enabled
        InterstitialAdManager.preload("language_screen", "interstitial")
    }

    var isProcessing by remember { mutableStateOf(false) }

    val handleConfirm: () -> Unit = {
        if (!isProcessing) {
            isProcessing = true
            Store.language = selectedLang
            Log.d("ADSMANAGER", "[language_screen][interstitial] Interstitial show triggered on language select")
            if (activity != null) {
                InterstitialAdManager.show(
                    activity = activity,
                    screenKey = "language_screen",
                    adKey = "interstitial",
                    onLoading = { loadingAd = it }
                ) {
                    Log.d("ADSMANAGER", "[language_screen][interstitial] Interstitial flow completed -> confirming language")
                    onConfirm(selectedLang)
                }
            } else {
                onConfirm(selectedLang)
            }
        }
    }

    val handleBack: () -> Unit = {
        if (onBack != null && !isProcessing) {
            isProcessing = true
            onBack()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Bar
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "Choose Language",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = InterFontFamily,
                        color = c.onBackground
                    )
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = handleBack, enabled = !isProcessing) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = c.onBackground
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = c.background
                )
            )

            // Search Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "Search language",
                            fontFamily = InterFontFamily,
                            fontSize = 15.sp,
                            color = Color(0xFF9DA3B4)
                        )
                    },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search",
                            tint = Color(0xFF9DA3B4),
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = c.surface,
                        unfocusedContainerColor = c.surface,
                        focusedBorderColor = c.primary,
                        unfocusedBorderColor = c.outline,
                        cursorColor = c.primary,
                        focusedTextColor = c.onSurface,
                        unfocusedTextColor = c.onSurface
                    )
                )
            }

            // Language List
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    count = filteredLanguages.size,
                    key = { filteredLanguages[it].tag + "_" + filteredLanguages[it].name }
                ) { index ->
                    val lang = filteredLanguages[index]
                    val isSelected = selectedLang == lang.name

                    Surface(
                        onClick = { selectedLang = lang.name },
                        shape = RoundedCornerShape(14.dp),
                        color = c.surface,
                        border = if (isSelected) BorderStroke(1.5.dp, c.primary) else BorderStroke(1.dp, c.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = lang.flag,
                                fontSize = 22.sp
                            )
                            Spacer(Modifier.width(14.dp))
                            Text(
                                text = lang.name,
                                fontFamily = InterFontFamily,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = 15.sp,
                                color = c.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier.size(22.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(c.primary)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .border(1.5.dp, Color(0xFFC7CCD8), CircleShape)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Continue Button placed above the bottom native ad
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                AppButton(
                    text = "Continue",
                    onClick = handleConfirm,
                    enabled = !isProcessing,
                    height = 52.dp
                )
            }

            // Native Ad at the bottom with Inline Banner fallback
            AppNativeAdView(
                screenKey = "language_screen",
                template = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
            )
        }

        AdLoadingDialog(
            isVisible = loadingAd
        )
    }
}
