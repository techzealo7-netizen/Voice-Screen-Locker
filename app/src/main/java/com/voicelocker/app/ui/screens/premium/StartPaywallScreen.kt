package com.voicelocker.app.ui.screens.premium

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.voicelocker.ads.BillingManager
import com.voicelocker.ads.RemoteConfigManager
import com.voicelocker.ads.findPreferredOffer
import com.voicelocker.ads.hasFreeTrial
import com.voicelocker.app.R
import com.voicelocker.app.data.local.Store
import com.voicelocker.app.ui.navigation.NavRoutes
import com.voicelocker.app.ui.theme.InterFontFamily
import com.voicelocker.app.util.toast

private data class ComparisonFeature(
    val title: String,
    val basic: Boolean,
    val premium: Boolean
)

@Composable
fun StartPaywallScreen(
    nav: NavHostController,
    onContinue: () -> Unit
) {
    val ctx = LocalContext.current
    val activity = ctx as? android.app.Activity
    val scrollState = rememberScrollState()

    val billingManager = remember { BillingManager.getInstance(ctx) }
    val isPremiumUser by billingManager.isPremium.collectAsState()
    val productDetailsMap by billingManager.productDetailsMap.collectAsState()

    LaunchedEffect(Unit) {
        billingManager.querySubscriptions()
    }

    LaunchedEffect(isPremiumUser) {
        if (isPremiumUser) {
            Store.onboarded = true
            onContinue()
        }
    }

    // Remote config parameters
    val initialCrossVisible = remember { RemoteConfigManager.isStartFlowPaywallCrossVisible() }
    val crossPositionRight = remember { RemoteConfigManager.isStartFlowPaywallCrossPositionRight() }

    // Controls whether cross icon is visible:
    // If cross_visible was false, it is initially hidden, but appears once Google Play sheet is dismissed/attempted
    var hasSheetBeenDismissed by remember { mutableStateOf(false) }
    val isCrossVisible = initialCrossVisible || hasSheetBeenDismissed

    var freeTrialEnabled by remember { mutableStateOf(true) }

    var isDismissing by remember { mutableStateOf(false) }

    val handleProceed = {
        if (!isDismissing) {
            isDismissing = true
            Store.onboarded = true
            onContinue()
        }
    }

    // Hardware back press behavior:
    // If cross is visible -> dismisses paywall
    // If cross is hidden -> reveals the cross icon on back press
    BackHandler(enabled = !isDismissing) {
        if (isCrossVisible) {
            handleProceed()
        } else {
            hasSheetBeenDismissed = true
        }
    }

    val features = remember {
        listOf(
            ComparisonFeature("Voice screen lock", basic = true, premium = true),
            ComparisonFeature("PIN & Pattern lock", basic = true, premium = true),
            ComparisonFeature("Custom lock themes", basic = false, premium = true),
            ComparisonFeature("Offline voice match", basic = false, premium = true),
            ComparisonFeature("Ad-free experience", basic = false, premium = true),
            ComparisonFeature("Premium experience", basic = false, premium = true),
            ComparisonFeature("24/7 customer support", basic = false, premium = true)
        )
    }

    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background == Color(0xFF0E1320)
    val pageBg = if (isDark) colorScheme.background else Color(0xFFF7F9FC)
    val cardBg = if (isDark) colorScheme.surface else Color.White
    val cardBorder = if (isDark) colorScheme.outline else Color(0xFFE2E8F0)
    val primaryTextColor = if (isDark) colorScheme.onSurface else Color(0xFF0F172A)
    val featureTextColor = if (isDark) colorScheme.onSurface else Color(0xFF1E293B)
    val secondaryTextColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
    val accentBlue = if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
    val activePlanBorder = if (isDark) Color(0xFF3B82F6) else Color(0xFF2563EB)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val screenHeight = maxHeight
        val stickyBarHeight = 96.dp
        val gapAboveCta = 16.dp
        val availableFirstFoldHeight = (screenHeight - stickyBarHeight - gapAboveCta).coerceAtLeast(460.dp)

        // Smooth responsive interpolation factor based on available space (range 640dp to 920dp screen height)
        val t = ((screenHeight.value - 640f) / (920f - 640f)).coerceIn(0f, 1f)

        val topBarVerticalPadding = (3.5f + t * 4.5f).dp
        val heroTopOffset = (6f + t * 4f).dp
        val heroHeight = (155f + t * 30f).dp
        val cardVerticalPadding = (10f + t * 4f).dp

        val topBarHeightEstimate = 34.dp + topBarVerticalPadding * 2
        val cardBaseEstimate = cardVerticalPadding * 2 + (32 + 23 * features.size).dp
        val baseSpacer = (8f + t * 10f).dp
        val paddingSlots = (features.size * 2).coerceAtLeast(1)
        val remainingForRows = availableFirstFoldHeight - topBarHeightEstimate - heroTopOffset - heroHeight - baseSpacer - cardBaseEstimate
        val rowVerticalPadding = (remainingForRows.value / paddingSlots.toFloat()).coerceIn(5.5f, 16f).dp

        // Dynamic spacer to ensure Comparison Card ends exactly gapAboveCta above sticky CTA bar
        val estimatedCardHeight = cardBaseEstimate + (rowVerticalPadding * paddingSlots)
        val spacerHeroToCard = (availableFirstFoldHeight - topBarHeightEstimate - heroTopOffset - heroHeight - estimatedCardHeight).coerceAtLeast(baseSpacer)

        // Main scrollable body
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(bottom = stickyBarHeight + 20.dp) // Space so content scrolls above fixed bottom bar
        ) {
            // First Fold (Top Bar + Hero Illustration + Comparison Card)
            // Sized so that on ALL devices of different pixel densities / aspect ratios,
            // the Comparison Card ends cleanly gapAboveCta (16.dp) above the sticky CTA bar.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = availableFirstFoldHeight)
            ) {
                // Top Bar with Dismiss Cross (Position controlled by remote config)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = topBarVerticalPadding)
                ) {
                    if (isCrossVisible) {
                        Box(
                            modifier = Modifier
                                .align(if (crossPositionRight) Alignment.CenterEnd else Alignment.CenterStart)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (isDark) Color(0xFF1E293B) else Color.Black.copy(alpha = 0.07f))
                                .clickable(enabled = !isDismissing) { handleProceed() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = if (isDark) Color(0xFFCBD5E1) else Color(0xFF475569),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Moves top illustration a little down from top bar
                Spacer(Modifier.height(heroTopOffset))

                // Top Hero Illustration Section: Voice locker emblem with circular arrows and 4 stroke badges
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroHeight)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val canvasSize = (heroHeight - 12.dp).coerceAtMost(170.dp)
                    // Circular connecting arrows drawn in background
                    Canvas(modifier = Modifier.size(canvasSize)) {
                        val strokeW = 4.dp.toPx()
                        val arrowColor = Color(0xFFF59E0B).copy(alpha = 0.85f) // Warm golden amber

                        // Arc 1 (Top right to bottom left)
                        drawArc(
                            color = arrowColor,
                            startAngle = 200f,
                            sweepAngle = 100f,
                            useCenter = false,
                            topLeft = Offset(14.dp.toPx(), 14.dp.toPx()),
                            size = Size(size.width - 28.dp.toPx(), size.height - 28.dp.toPx()),
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )

                        // Arc 2 (Bottom left to top right)
                        drawArc(
                            color = arrowColor,
                            startAngle = 20f,
                            sweepAngle = 100f,
                            useCenter = false,
                            topLeft = Offset(14.dp.toPx(), 14.dp.toPx()),
                            size = Size(size.width - 28.dp.toPx(), size.height - 28.dp.toPx()),
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                    }

                    // Center Icon Emblem
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .shadow(8.dp, RoundedCornerShape(20.dp), spotColor = Color(0xFF2563EB).copy(alpha = 0.35f))
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF3B82F6), Color(0xFF1D4ED8))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ia_app_icon),
                            contentDescription = "App Icon",
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }

                    // 4 Stroked Feature Badges with comfortable spacing matching reference
                    HeroFeatureBadge(
                        icon = "🎙️",
                        text = "Voice Lock",
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 10.dp, top = 4.dp)
                    )

                    HeroFeatureBadge(
                        icon = "🔢",
                        text = "PIN & Pattern",
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 10.dp, top = 4.dp)
                    )

                    HeroFeatureBadge(
                        icon = "📸",
                        text = "Intruder Alert",
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 12.dp, bottom = 4.dp)
                    )

                    HeroFeatureBadge(
                        icon = "🎨",
                        text = "4K Themes",
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 12.dp, bottom = 4.dp)
                    )
                }

                Spacer(Modifier.height(spacerHeroToCard))

                // Comparison Card (White container with Basic vs Premium columns)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .shadow(elevation = if (isDark) 0.dp else 2.dp, shape = RoundedCornerShape(20.dp)),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    border = BorderStroke(1.dp, cardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = cardVerticalPadding)
                    ) {
                        // Header row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = "BASIC",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = InterFontFamily,
                                color = secondaryTextColor,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(52.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "PREMIUM",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = InterFontFamily,
                                color = accentBlue,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(68.dp)
                            )
                        }

                        HorizontalDivider(
                            color = if (isDark) colorScheme.outline else Color(0xFFF1F5F9),
                            thickness = 1.dp
                        )

                        // Feature list rows
                        features.forEachIndexed { index, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = rowVerticalPadding),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.title,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Normal,
                                    fontFamily = InterFontFamily,
                                    color = featureTextColor,
                                    modifier = Modifier.weight(1f)
                                )

                                // Basic column status
                                Box(
                                    modifier = Modifier.width(52.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (item.basic) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Included",
                                            tint = Color(0xFF22C55E),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Not included",
                                            tint = Color(0xFFEF4444),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Spacer(Modifier.width(8.dp))

                                // Premium column status (Always included)
                                Box(
                                    modifier = Modifier.width(68.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Included",
                                        tint = Color(0xFF22C55E),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            if (index < features.lastIndex) {
                                HorizontalDivider(
                                    color = if (isDark) colorScheme.outline.copy(alpha = 0.6f) else Color(0xFFF8FAFC),
                                    thickness = 0.5.dp
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(gapAboveCta))

            // Enable Free Trial Card with Toggle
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

            // Price Plan Card (Active selected outline matching reference)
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
                colors = CardDefaults.cardColors(
                    containerColor = planCardBg
                ),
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

            Spacer(Modifier.height(12.dp))

            // Disclaimer text
            Text(
                text = if (freeTrialEnabled) {
                    "Subscriptions renew automatically after trial. Cancel anytime in Google Play. By continuing, you agree to our Terms and Privacy Policy."
                } else {
                    "Subscriptions renew automatically each week. Cancel anytime in Google Play. By continuing, you agree to our Terms and Privacy Policy."
                },
                fontSize = 11.5.sp,
                fontFamily = InterFontFamily,
                color = secondaryTextColor,
                textAlign = TextAlign.Center,
                lineHeight = 16.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            )

            Spacer(Modifier.height(8.dp))

            // Privacy Policy link centered in row inside the scroll above the CTA button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Privacy Policy",
                    fontSize = 12.sp,
                    fontFamily = InterFontFamily,
                    color = secondaryTextColor,
                    textDecoration = TextDecoration.Underline,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://sites.google.com/view/voicelockscren/home"))
                            runCatching { ctx.startActivity(intent) }
                        }
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            Spacer(Modifier.height(16.dp))
        }

        // Fixed Bottom Sticky Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0.0f to pageBg.copy(alpha = 0f),
                        0.08f to pageBg,
                        1.0f to pageBg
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
            val hasFreeTrial = freeTrialEnabled && activeOffer.hasFreeTrial()

            Button(
                onClick = {
                    hasSheetBeenDismissed = true
                    if (activity != null) {
                        billingManager.launchPurchaseFlow(
                            activity = activity,
                            productId = activeProductId,
                            selectedOfferToken = activeOffer?.offerToken,
                            onFailure = { errorMsg ->
                                ctx.toast(errorMsg)
                            }
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2B80FF)),
                shape = RoundedCornerShape(26.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = if (hasFreeTrial) "Continue for Free" else "Continue",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = InterFontFamily,
                    color = Color.White
                )
            }

            Spacer(Modifier.height(6.dp))

            Text(
                text = if (hasFreeTrial) "No payment now" else "Cancel anytime in Google Play",
                fontSize = 12.sp,
                fontFamily = InterFontFamily,
                color = secondaryTextColor
            )
        }
    }
}

/**
 * Capsule badge with rounded corners, subtle shadow, and clean stroke border
 * matching the reference illustration around the central logo.
 */
@Composable
private fun HeroFeatureBadge(
    icon: String,
    text: String,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background == Color(0xFF0E1320)

    Surface(
        modifier = modifier
            .shadow(elevation = if (isDark) 0.dp else 2.dp, shape = RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        color = if (isDark) colorScheme.surface else Color.White,
        border = BorderStroke(1.5.dp, if (isDark) colorScheme.outline else Color(0xFFE2E8F0))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = icon,
                fontSize = 13.sp
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = InterFontFamily,
                color = if (isDark) colorScheme.onSurface else Color(0xFF0F172A)
            )
        }
    }
}
