package com.voicelocker.app.ui.screens.premium

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.voicelocker.ads.AdLoadingDialog
import com.voicelocker.ads.AdManager
import com.voicelocker.ads.BillingManager
import com.voicelocker.ads.InterstitialAdManager
import com.voicelocker.ads.RemoteConfigManager
import com.voicelocker.ads.findPreferredOffer
import com.voicelocker.app.R
import com.voicelocker.app.data.local.Store
import com.voicelocker.app.ui.theme.InterFontFamily
import com.voicelocker.app.util.toast
import kotlinx.coroutines.launch

private data class PaywallFeatureRow(
    val title: String,
    val subtitle: String,
    val freeIncluded: Boolean,
    val icon: ImageVector? = null,
    val iconTint: Color = Color(0xFF2563EB),
    val isNoAdsIcon: Boolean = false
)

@Composable
fun StartPaywallScreen(
    nav: NavHostController,
    onContinue: () -> Unit
) {
    val ctx = LocalContext.current
    val activity = ctx as? android.app.Activity
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    val billingManager = remember { BillingManager.getInstance(ctx) }
    val isPremiumUser by billingManager.isPremium.collectAsState()
    val productDetailsMap by billingManager.productDetailsMap.collectAsState()

    var loadingAd by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        billingManager.querySubscriptions()
        InterstitialAdManager.preload("in_app_screen", "interstitial")
    }

    // Remote config parameters
    val configVersion by RemoteConfigManager.configVersion.collectAsState()
    val crossPositionRight = remember(configVersion) { RemoteConfigManager.isStartFlowPaywallCrossPositionRight() }

    // Cross icon is initially hidden and revealed only after the user taps START NOW
    // and dismisses the Google Play price sheet without purchasing.
    var isCrossVisible by remember { mutableStateOf(false) }
    var awaitingBillingSheet by remember { mutableStateOf(false) }

    var freeTrialEnabled by remember { mutableStateOf(true) }
    var isDismissing by remember { mutableStateOf(false) }

    LaunchedEffect(billingManager) {
        billingManager.purchaseFlowEvents.collect { event ->
            if (!awaitingBillingSheet) return@collect
            awaitingBillingSheet = false
            when (event) {
                is BillingManager.PurchaseFlowEvent.Canceled,
                is BillingManager.PurchaseFlowEvent.Failed -> {
                    if (!isPremiumUser) {
                        isCrossVisible = true
                    }
                }
                is BillingManager.PurchaseFlowEvent.Purchased -> Unit
            }
        }
    }

    val finishPaywall: () -> Unit = {
        Store.onboarded = true
        onContinue()
    }

    val handleProceed: (Boolean) -> Unit = { showDismissInter ->
        if (!isDismissing) {
            isDismissing = true
            if (showDismissInter && activity != null && !isPremiumUser && AdManager.isInterstitialEnabled("in_app_screen", "interstitial")) {
                InterstitialAdManager.show(
                    activity = activity,
                    screenKey = "in_app_screen",
                    adKey = "interstitial",
                    onLoading = { loadingAd = it }
                ) {
                    finishPaywall()
                }
            } else {
                finishPaywall()
            }
        }
    }

    LaunchedEffect(isPremiumUser) {
        if (isPremiumUser) {
            handleProceed(false)
        }
    }

    // Hardware back press behavior:
    // If cross is visible -> dismisses paywall; while hidden -> consume back press
    BackHandler(enabled = !isDismissing) {
        if (isCrossVisible) {
            handleProceed(true)
        }
    }

    val features = remember {
        listOf(
            PaywallFeatureRow(
                title = "Voice Lock",
                subtitle = "Unlock your app with your voice.",
                freeIncluded = true,
                icon = Icons.Filled.Mic,
                iconTint = Color(0xFF1D88FE)
            ),
            PaywallFeatureRow(
                title = "Fingerprint Lock",
                subtitle = "Access quickly and securely.",
                freeIncluded = true,
                icon = Icons.Filled.Fingerprint,
                iconTint = Color(0xFF22C55E)
            ),
            PaywallFeatureRow(
                title = "Pattern Lock",
                subtitle = "Draw a pattern to keep it private.",
                freeIncluded = true,
                icon = Icons.Filled.Apps,
                iconTint = Color(0xFF2563EB)
            ),
            PaywallFeatureRow(
                title = "Voice Notes",
                subtitle = "Create ad-free private voice notes.",
                freeIncluded = true,
                icon = Icons.Filled.Description,
                iconTint = Color(0xFF38BDF8)
            ),
            PaywallFeatureRow(
                title = "Remove Ads",
                subtitle = "Enjoy an ad-free experience.",
                freeIncluded = false,
                isNoAdsIcon = true
            ),
            PaywallFeatureRow(
                title = "Wallpaper",
                subtitle = "Access exclusive wallpapers.",
                freeIncluded = false,
                icon = Icons.Filled.Image,
                iconTint = Color(0xFF4F46E5)
            ),
            PaywallFeatureRow(
                title = "24/7 Customer Support",
                subtitle = "Get help anytime, anywhere.",
                freeIncluded = false,
                icon = Icons.Filled.HeadsetMic,
                iconTint = Color(0xFF2563EB)
            )
        )
    }

    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background == Color(0xFF0E1320)
    val pageTopBg = if (isDark) Color(0xFF13223F) else Color(0xFFD7ECFF)
    val pageMidBg = if (isDark) Color(0xFF0E1320) else Color(0xFFF3F8FF)
    val pageBottomBg = if (isDark) Color(0xFF101B33) else Color(0xFFE3F0FF)
    val cardBg = if (isDark) colorScheme.surface else Color.White
    val cardBorder = if (isDark) colorScheme.outline else Color(0xFFE2ECF8)
    val primaryTextColor = if (isDark) colorScheme.onSurface else Color(0xFF0B1B3B)
    val secondaryTextColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)
    val accentBlue = if (isDark) Color(0xFF60A5FA) else Color(0xFF2474FF)
    val premiumColTint = if (isDark) Color(0xFF2A2315) else Color(0xFFFFF5DF)
    val premiumHeaderText = if (isDark) Color(0xFFFBBF24) else Color(0xFF8C5311)
    val activePlanBorder = if (isDark) Color(0xFF3B82F6) else Color(0xFF2563EB)

    val pageBrush = remember(isDark) {
        Brush.verticalGradient(
            0.0f to pageTopBg,
            0.35f to pageMidBg,
            0.78f to pageMidBg,
            1.0f to pageBottomBg
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val screenHeight = maxHeight
        val stickyBarHeight = 112.dp
        val gapAboveCta = 12.dp
        val availableFirstFoldHeight = (screenHeight - stickyBarHeight - gapAboveCta).coerceAtLeast(460.dp)

        // Smooth responsive sizing across screen heights (640dp..920dp)
        val t = ((screenHeight.value - 640f) / (920f - 640f)).coerceIn(0f, 1f)
        val bannerHeight = (88f + t * 26f).dp
        val headerGap = (2f + t * 4f).dp
        val cardSpacer = (10f + t * 6f).dp
        val cardHeaderHeight = 38.dp
        val cardFixedOverhead = bannerHeight + headerGap + 68.dp + cardSpacer + cardHeaderHeight + 48.dp
        val perRowTarget = ((availableFirstFoldHeight - cardFixedOverhead).value / features.size.toFloat())
            .coerceIn(38f, 52f).dp

        // Main scrollable body
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(bottom = stickyBarHeight + 16.dp)
        ) {
            // First Fold: Top banner + Go Premium + Features Comparison Card + Guidelines
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = availableFirstFoldHeight),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header Box: Dismiss Cross overlaps top corner beside the centered crown banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, start = 16.dp, end = 16.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.premium_banner_1),
                        contentDescription = "Premium Crown",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 4.dp)
                            .height(bannerHeight)
                            .aspectRatio(495f / 200f)
                    )

                    if (isCrossVisible) {
                        Box(
                            modifier = Modifier
                                .align(if (crossPositionRight) Alignment.TopEnd else Alignment.TopStart)
                                .padding(top = 4.dp)
                                .size(34.dp)
                                .shadow(if (isDark) 0.dp else 2.dp, CircleShape)
                                .clip(CircleShape)
                                .background(
                                    if (isDark) Color(0xFF1E293B).copy(alpha = 0.9f)
                                    else Color.White.copy(alpha = 0.88f)
                                )
                                .clickable(enabled = !isDismissing) { handleProceed(true) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = if (isDark) Color(0xFFCBD5E1) else Color(0xFF334155),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(headerGap))

                // Title: "Go Premium"
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = primaryTextColor, fontWeight = FontWeight.ExtraBold)) {
                            append("Go ")
                        }
                        withStyle(SpanStyle(color = accentBlue, fontWeight = FontWeight.ExtraBold)) {
                            append("Premium")
                        }
                    },
                    fontSize = 27.sp,
                    fontFamily = InterFontFamily,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(4.dp))

                // Subtitle matching reference screenshot
                Text(
                    text = "Unlock all features and keep your app\nmore secure and private.",
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Normal,
                    fontFamily = InterFontFamily,
                    color = secondaryTextColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )

                Spacer(Modifier.height(cardSpacer))

                // Features Comparison Card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .shadow(elevation = if (isDark) 0.dp else 4.dp, shape = RoundedCornerShape(20.dp)),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    border = BorderStroke(1.dp, cardBorder)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        // Continuous soft gold background strip behind the Premium column
                        Row(
                            modifier = Modifier
                                .matchParentSize()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Spacer(Modifier.weight(1f))
                            Box(
                                modifier = Modifier
                                    .width(78.dp)
                                    .fillMaxHeight()
                                    .background(premiumColTint)
                            )
                            Spacer(Modifier.width(52.dp))
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                        ) {
                            // Header Row: Features | Crown Premium | Free
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(cardHeaderHeight),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Features",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = InterFontFamily,
                                    color = primaryTextColor,
                                    modifier = Modifier.weight(1f)
                                )

                                Row(
                                    modifier = Modifier.width(78.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CrownIcon(
                                        color = Color(0xFFD97706),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = "Premium",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = InterFontFamily,
                                        color = premiumHeaderText
                                    )
                                }

                                Text(
                                    text = "Free",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = InterFontFamily,
                                    color = secondaryTextColor,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.width(52.dp)
                                )
                            }

                            HorizontalDivider(
                                color = if (isDark) colorScheme.outline else Color(0xFFEAF1F8),
                                thickness = 1.dp
                            )

                            // 7 Feature Rows
                            features.forEachIndexed { index, item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = perRowTarget)
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Feature Icon
                                    Box(
                                        modifier = Modifier.size(28.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (item.isNoAdsIcon) {
                                            NoAdsBadgeIcon(modifier = Modifier.size(22.dp))
                                        } else if (item.icon != null) {
                                            Icon(
                                                imageVector = item.icon,
                                                contentDescription = null,
                                                tint = item.iconTint,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }

                                    Spacer(Modifier.width(10.dp))

                                    // Feature Title + Subtitle
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = InterFontFamily,
                                            color = primaryTextColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.subtitle,
                                            fontSize = 10.5.sp,
                                            lineHeight = 13.sp,
                                            fontWeight = FontWeight.Normal,
                                            fontFamily = InterFontFamily,
                                            color = secondaryTextColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    // Premium column status (Always golden check)
                                    Box(
                                        modifier = Modifier.width(78.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        StatusCircleBadge(
                                            included = true,
                                            fillColor = Color(0xFFF59E0B)
                                        )
                                    }

                                    // Free column status (Gray check or X)
                                    Box(
                                        modifier = Modifier.width(52.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        StatusCircleBadge(
                                            included = item.freeIncluded,
                                            fillColor = if (isDark) Color(0xFF64748B) else Color(0xFF94A3B8)
                                        )
                                    }
                                }

                                if (index < features.lastIndex) {
                                    HorizontalDivider(
                                        color = if (isDark) colorScheme.outline.copy(alpha = 0.55f) else Color(0xFFF1F5F9),
                                        thickness = 0.7.dp
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Guideline text matching reference screenshot
                Text(
                    text = "Your subscription will auto-renew unless canceled,\nas per Google Play Store guidelines.",
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    fontFamily = InterFontFamily,
                    color = secondaryTextColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                )
            }

            Spacer(Modifier.height(18.dp))

            // Scrollable Plan Details & Free Trial Toggle (below initial fold / reached via Subscription Details)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .shadow(elevation = if (isDark) 0.dp else 1.dp, shape = RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = BorderStroke(1.dp, cardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Enable Free Trial",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = InterFontFamily,
                        color = primaryTextColor,
                        modifier = Modifier.weight(1f)
                    )

                    Switch(
                        checked = freeTrialEnabled,
                        onCheckedChange = { freeTrialEnabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF2B80FF),
                            uncheckedThumbColor = if (isDark) Color(0xFFE2E8F0) else Color.White,
                            uncheckedTrackColor = if (isDark) Color(0xFF334155) else Color(0xFFCBD5E1)
                        )
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            val trialDetails = productDetailsMap[BillingManager.PRODUCT_START_WEEKLY_TRIAL]
            val dynamicTrialPrice = trialDetails
                ?.findPreferredOffer(preferFreeTrial = true)
                ?.pricingPhases
                ?.pricingPhaseList
                ?.lastOrNull()
                ?.formattedPrice

            val mainDetails = productDetailsMap[BillingManager.PRODUCT_START_WEEKLY_MAIN]
            val dynamicMainPrice = mainDetails
                ?.findPreferredOffer(preferFreeTrial = false)
                ?.pricingPhases
                ?.pricingPhaseList
                ?.lastOrNull()
                ?.formattedPrice

            val planCardBg = if (isDark) {
                if (freeTrialEnabled) Color(0xFF162544) else colorScheme.surface
            } else {
                if (freeTrialEnabled) Color(0xFFF0F6FF) else Color(0xFFF8FAFC)
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .shadow(elevation = if (isDark) 0.dp else 1.dp, shape = RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = planCardBg),
                border = BorderStroke(2.dp, activePlanBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Weekly Access",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = InterFontFamily,
                            color = primaryTextColor
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (freeTrialEnabled) {
                                if (!dynamicTrialPrice.isNullOrBlank()) {
                                    "3 days free trial, then $dynamicTrialPrice/week"
                                } else {
                                    "3 days free trial, then price shown by Google Play"
                                }
                            } else {
                                if (!dynamicMainPrice.isNullOrBlank()) {
                                    "$dynamicMainPrice / week, cancel anytime"
                                } else {
                                    "Weekly access, cancel anytime"
                                }
                            },
                            fontSize = 12.sp,
                            fontFamily = InterFontFamily,
                            color = secondaryTextColor
                        )
                    }

                    if (freeTrialEnabled) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "TRIAL",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = InterFontFamily,
                                color = accentBlue,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                text = "INCLUDED",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = InterFontFamily,
                                color = accentBlue,
                                letterSpacing = 0.5.sp
                            )
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.End) {
                            if (!dynamicMainPrice.isNullOrBlank()) {
                                Text(
                                    text = dynamicMainPrice,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = InterFontFamily,
                                    color = accentBlue
                                )
                                Text(
                                    text = "per week",
                                    fontSize = 11.sp,
                                    fontFamily = InterFontFamily,
                                    color = secondaryTextColor
                                )
                            } else {
                                Text(
                                    text = "WEEKLY",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = InterFontFamily,
                                    color = accentBlue,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }

        // Fixed Bottom Sticky Bar matching reference CTA + Footer Links
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0.0f to pageBottomBg.copy(alpha = 0f),
                        0.15f to pageBottomBg.copy(alpha = 0.96f),
                        1.0f to pageBottomBg
                    )
                )
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val activeProductId = if (freeTrialEnabled) {
                BillingManager.PRODUCT_START_WEEKLY_TRIAL
            } else {
                BillingManager.PRODUCT_START_WEEKLY_MAIN
            }
            val activeOffer = productDetailsMap[activeProductId]
                ?.findPreferredOffer(preferFreeTrial = freeTrialEnabled)

            val ctaGradient = Brush.horizontalGradient(
                listOf(
                    Color(0xFF36B3FF),
                    Color(0xFF1D74FF),
                    Color(0xFF2C86FF)
                )
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .shadow(
                        elevation = 8.dp,
                        shape = RoundedCornerShape(27.dp),
                        ambientColor = Color(0xFF1D74FF),
                        spotColor = Color(0xFF1D74FF)
                    )
                    .clip(RoundedCornerShape(27.dp))
                    .background(ctaGradient)
                    .clickable {
                        if (activity != null) {
                            awaitingBillingSheet = true
                            billingManager.launchPurchaseFlow(
                                activity = activity,
                                productId = activeProductId,
                                selectedOfferToken = activeOffer?.offerToken,
                                onFailure = { errorMsg ->
                                    awaitingBillingSheet = false
                                    isCrossVisible = true
                                    ctx.toast(errorMsg)
                                }
                            )
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_pro),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(Color.White),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "START NOW",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = InterFontFamily,
                        color = Color.White,
                        letterSpacing = 0.5.sp
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Footer Row: Privacy Policy | Subscription Details
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://sites.google.com/view/voicelockscren/home"))
                            runCatching { ctx.startActivity(intent) }
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VerifiedUser,
                        contentDescription = null,
                        tint = accentBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Privacy Policy",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = InterFontFamily,
                        color = accentBlue,
                        textDecoration = TextDecoration.Underline
                    )
                }

                Box(
                    modifier = Modifier
                        .padding(horizontal = 10.dp)
                        .width(1.dp)
                        .height(14.dp)
                        .background(if (isDark) colorScheme.outline else Color(0xFFCBD5E1))
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            coroutineScope.launch {
                                scrollState.animateScrollTo(scrollState.maxValue)
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = accentBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Subscription Details",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = InterFontFamily,
                        color = accentBlue,
                        textDecoration = TextDecoration.Underline
                    )
                }
            }
        }

        AdLoadingDialog(isVisible = loadingAd)
    }
}

@Composable
private fun StatusCircleBadge(
    included: Boolean,
    fillColor: Color
) {
    Box(
        modifier = Modifier
            .size(21.dp)
            .clip(CircleShape)
            .background(fillColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (included) Icons.Filled.Check else Icons.Filled.Close,
            contentDescription = if (included) "Included" else "Not included",
            tint = Color.White,
            modifier = Modifier.size(13.dp)
        )
    }
}

@Composable
private fun CrownIcon(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.1f, h * 0.78f)
            lineTo(w * 0.04f, h * 0.28f)
            lineTo(w * 0.30f, h * 0.52f)
            lineTo(w * 0.50f, h * 0.16f)
            lineTo(w * 0.70f, h * 0.52f)
            lineTo(w * 0.96f, h * 0.28f)
            lineTo(w * 0.90f, h * 0.78f)
            close()
        }
        drawPath(path = path, color = color)
        drawLine(
            color = color,
            start = Offset(w * 0.14f, h * 0.90f),
            end = Offset(w * 0.86f, h * 0.90f),
            strokeWidth = h * 0.11f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun NoAdsBadgeIcon(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xFFF1F5F9)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "AD",
            fontSize = 8.5.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = InterFontFamily,
            color = Color(0xFF1E3A8A)
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pad = size.minDimension * 0.12f
            drawCircle(
                color = Color(0xFF94A3B8),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.4.dp.toPx())
            )
            drawLine(
                color = Color(0xFFEF4444),
                start = Offset(pad, size.height - pad),
                end = Offset(size.width - pad, pad),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}
