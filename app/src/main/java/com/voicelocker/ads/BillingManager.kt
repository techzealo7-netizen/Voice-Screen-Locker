package com.voicelocker.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.*
import com.voicelocker.app.data.local.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Robust Google Play Billing Manager implementing Google Play In-App Billing subscriptions.
 * Supports querying subscription product details, launching the Google Play purchase flow,
 * verifying and acknowledging purchases, and automatically restoring active subscriptions.
 */
class BillingManager private constructor(context: Context) : PurchasesUpdatedListener, BillingClientStateListener {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(Dispatchers.IO)
    private val mainScope = CoroutineScope(Dispatchers.Main)

    private val _isPremium = MutableStateFlow(Store.isPremiumUser)
    val isPremium: StateFlow<Boolean> = _isPremium.asStateFlow()

    // Map of product ID (e.g., "weekly_subscription", "monthly_subscription", "yearly_subscription") to queried ProductDetails
    private val _productDetailsMap = MutableStateFlow<Map<String, ProductDetails>>(emptyMap())
    val productDetailsMap: StateFlow<Map<String, ProductDetails>> = _productDetailsMap.asStateFlow()

    private val _isBillingReady = MutableStateFlow(false)
    val isBillingReady: StateFlow<Boolean> = _isBillingReady.asStateFlow()

    sealed class PurchaseFlowEvent {
        data object Purchased : PurchaseFlowEvent()
        data object Canceled : PurchaseFlowEvent()
        data class Failed(val responseCode: Int, val debugMessage: String) : PurchaseFlowEvent()
    }

    private val _purchaseFlowEvents = MutableSharedFlow<PurchaseFlowEvent>(extraBufferCapacity = 4)
    val purchaseFlowEvents: SharedFlow<PurchaseFlowEvent> = _purchaseFlowEvents.asSharedFlow()

    @Volatile
    private var lastQueryError: String? = null

    @Volatile
    private var unfetchedStatusByProductId: Map<String, Int> = emptyMap()

    @Volatile
    private var isConnecting = false

    private val pendingReadyCallbacks = mutableListOf<(Boolean) -> Unit>()

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .build()

    init {
        startBillingConnection()
    }

    private fun startBillingConnection(onConnected: ((Boolean) -> Unit)? = null) {
        if (billingClient.isReady) {
            _isBillingReady.value = true
            onConnected?.let { cb -> mainScope.launch { cb(true) } }
            return
        }
        if (onConnected != null) {
            synchronized(pendingReadyCallbacks) {
                pendingReadyCallbacks.add(onConnected)
            }
        }
        if (!isConnecting) {
            isConnecting = true
            billingClient.startConnection(this)
        }
    }

    private fun drainPendingReadyCallbacks(ready: Boolean) {
        val callbacks = synchronized(pendingReadyCallbacks) {
            pendingReadyCallbacks.toList().also { pendingReadyCallbacks.clear() }
        }
        if (callbacks.isNotEmpty()) {
            mainScope.launch {
                callbacks.forEach { it(ready) }
            }
        }
    }

    override fun onBillingSetupFinished(billingResult: BillingResult) {
        isConnecting = false
        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            Log.d(TAG, "Billing setup finished successfully")
            _isBillingReady.value = true
            drainPendingReadyCallbacks(true)
            querySubscriptions()
            queryPurchases()
        } else {
            Log.e(TAG, "Billing setup failed with response code: ${billingResult.responseCode} - ${billingResult.debugMessage}")
            _isBillingReady.value = false
            lastQueryError = "Play Billing unavailable (${billingResult.responseCode})"
            drainPendingReadyCallbacks(false)
        }
    }

    override fun onBillingServiceDisconnected() {
        Log.w(TAG, "Billing service disconnected, attempting reconnection...")
        isConnecting = false
        _isBillingReady.value = false
        startBillingConnection()
    }

    /**
     * Query subscription products configured in Google Play Console.
     */
    fun querySubscriptions(onComplete: (() -> Unit)? = null) {
        if (!billingClient.isReady) {
            startBillingConnection { ready ->
                if (ready) {
                    querySubscriptions(onComplete)
                } else {
                    onComplete?.invoke()
                }
            }
            return
        }

        val productList = SUBSCRIPTION_PRODUCT_IDS.distinct().map { productId ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(productId)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        }

        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { billingResult, productDetailsResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val detailsList = productDetailsResult.productDetailsList
                val unfetched = productDetailsResult.unfetchedProductList
                unfetchedStatusByProductId = unfetched.associate { it.productId to it.statusCode }
                if (unfetched.isNotEmpty()) {
                    val summary = unfetched.joinToString { "${it.productId}:${it.statusCode}" }
                    Log.w(TAG, "Unfetched subscription products: $summary")
                }
                lastQueryError = null
                Log.d(TAG, "Successfully fetched ${detailsList.size} subscription product details")
                _productDetailsMap.value = detailsList.associateBy { it.productId }
            } else {
                lastQueryError = "${billingResult.responseCode}: ${billingResult.debugMessage}"
                Log.e(TAG, "queryProductDetailsAsync failed: ${billingResult.responseCode} - ${billingResult.debugMessage}")
            }
            if (onComplete != null) {
                mainScope.launch { onComplete() }
            }
        }
    }

    /**
     * Launch Google Play Billing subscription purchase flow.
     */
    fun launchPurchaseFlow(
        activity: Activity,
        productId: String,
        selectedOfferToken: String? = null,
        onFailure: (String) -> Unit = {}
    ) {
        val existingDetails = _productDetailsMap.value[productId]
        if (billingClient.isReady && existingDetails != null) {
            launchBillingSheet(activity, existingDetails, productId, selectedOfferToken, onFailure)
            return
        }

        Log.w(TAG, "ProductDetails not cached for $productId (ready=${billingClient.isReady}), refreshing before launch...")
        querySubscriptions {
            if (activity.isFinishing || activity.isDestroyed) return@querySubscriptions
            val refreshedDetails = _productDetailsMap.value[productId]
            if (refreshedDetails != null && billingClient.isReady) {
                launchBillingSheet(activity, refreshedDetails, productId, selectedOfferToken, onFailure)
            } else {
                onFailure(buildUnavailableMessage(productId))
            }
        }
    }

    private fun buildUnavailableMessage(productId: String): String {
        return when (unfetchedStatusByProductId[productId]) {
            UnfetchedProduct.StatusCode.PRODUCT_NOT_FOUND ->
                "Subscription '$productId' not found in Google Play. Check Play Console or test track."
            UnfetchedProduct.StatusCode.NO_ELIGIBLE_OFFER ->
                "No eligible subscription offer available for your Google Play account."
            UnfetchedProduct.StatusCode.INVALID_PRODUCT_ID_FORMAT ->
                "Invalid subscription product ID: $productId"
            else -> {
                val err = lastQueryError
                if (!err.isNullOrBlank()) {
                    "Unable to load subscription ($err). Please try again."
                } else if (!billingClient.isReady) {
                    "Google Play Billing is not ready. Please check Play Store and try again."
                } else {
                    "Subscription details unavailable right now. Please try again."
                }
            }
        }
    }

    private fun launchBillingSheet(
        activity: Activity,
        productDetails: ProductDetails,
        productId: String,
        selectedOfferToken: String?,
        onFailure: (String) -> Unit
    ) {
        val offerToken = selectedOfferToken
            ?: productDetails.findPreferredOffer(preferFreeTrial = true)?.offerToken

        if (offerToken == null) {
            Log.e(TAG, "No offer token available for subscription product: $productId")
            onFailure("Unable to retrieve subscription offer. Please try again.")
            return
        }

        val productDetailsParamsList = listOf(
            BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(productDetails)
                .setOfferToken(offerToken)
                .build()
        )

        val billingFlowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(productDetailsParamsList)
            .build()

        val responseCode = billingClient.launchBillingFlow(activity, billingFlowParams).responseCode
        if (responseCode != BillingClient.BillingResponseCode.OK) {
            Log.e(TAG, "launchBillingFlow failed with response code: $responseCode")
            onFailure("Could not open Google Play payment dialog ($responseCode)")
        }
    }

    /**
     * Listener called when a purchase is updated (completed, canceled, etc.).
     */
    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: List<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val purchasedItems = purchases?.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }.orEmpty()
                if (purchasedItems.isNotEmpty()) {
                    purchasedItems.forEach { purchase ->
                        handlePurchase(purchase)
                    }
                    _purchaseFlowEvents.tryEmit(PurchaseFlowEvent.Purchased)
                } else if (!purchases.isNullOrEmpty()) {
                    purchases.forEach { purchase ->
                        handlePurchase(purchase)
                    }
                } else {
                    _purchaseFlowEvents.tryEmit(PurchaseFlowEvent.Canceled)
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                Log.d(TAG, "Purchase canceled by user")
                _purchaseFlowEvents.tryEmit(PurchaseFlowEvent.Canceled)
            }
            else -> {
                Log.e(TAG, "onPurchasesUpdated error: ${billingResult.responseCode} - ${billingResult.debugMessage}")
                _purchaseFlowEvents.tryEmit(
                    PurchaseFlowEvent.Failed(billingResult.responseCode, billingResult.debugMessage)
                )
            }
        }
    }

    private fun handlePurchase(purchase: Purchase) {
        if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
            setPremium(true)
            if (!purchase.isAcknowledged) {
                val acknowledgePurchaseParams = AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(purchase.purchaseToken)
                    .build()
                billingClient.acknowledgePurchase(acknowledgePurchaseParams) { billingResult ->
                    if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                        Log.d(TAG, "Purchase acknowledged successfully: ${purchase.orderId}")
                    } else {
                        Log.e(TAG, "Failed to acknowledge purchase: ${billingResult.debugMessage}")
                    }
                }
            }
        }
    }

    /**
     * Query existing active purchases to restore subscriptions.
     */
    fun queryPurchases(onComplete: ((Boolean) -> Unit)? = null) {
        if (!billingClient.isReady) {
            startBillingConnection()
            onComplete?.invoke(isPremiumUser())
            return
        }

        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        billingClient.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                var hasActiveSubscription = false
                for (purchase in purchases) {
                    if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                        hasActiveSubscription = true
                        handlePurchase(purchase)
                    }
                }
                setPremium(hasActiveSubscription)
                Log.d(TAG, "Active subscriptions found: $hasActiveSubscription")
                onComplete?.invoke(hasActiveSubscription)
            } else {
                Log.e(TAG, "queryPurchasesAsync failed: ${billingResult.responseCode} - ${billingResult.debugMessage}")
                onComplete?.invoke(isPremiumUser())
            }
        }
    }

    fun isPremiumUser(): Boolean = _isPremium.value

    fun setPremium(premium: Boolean) {
        _isPremium.value = premium
        Store.isPremiumUser = premium
    }

    companion object {
        private const val TAG = "BillingManager"

        // Subscription product IDs configured in Google Play Console
        const val PRODUCT_START_WEEKLY_TRIAL = "weekly_3day_trail_subscription"
        const val PRODUCT_START_WEEKLY_MAIN = "weekly_subscription"
        const val PRODUCT_WEEKLY = "weekly_subscription"
        const val PRODUCT_MONTHLY = "monthly_subscription"
        const val PRODUCT_YEARLY = "yearly_subscription"

        val SUBSCRIPTION_PRODUCT_IDS = listOf(
            PRODUCT_START_WEEKLY_TRIAL,
            PRODUCT_START_WEEKLY_MAIN,
            PRODUCT_WEEKLY,
            PRODUCT_MONTHLY,
            PRODUCT_YEARLY
        )

        @Volatile
        private var instance: BillingManager? = null

        fun getInstance(context: Context? = null): BillingManager {
            return instance ?: synchronized(this) {
                instance ?: BillingManager(
                    context ?: throw IllegalStateException("Context must not be null when initializing BillingManager for the first time")
                ).also { instance = it }
            }
        }
    }
}

fun ProductDetails.SubscriptionOfferDetails?.hasFreeTrial(): Boolean {
    return this?.pricingPhases?.pricingPhaseList?.any { it.priceAmountMicros == 0L } == true
}

fun ProductDetails?.hasFreeTrial(): Boolean {
    return this?.subscriptionOfferDetails?.any { it.hasFreeTrial() } == true
}

fun ProductDetails.findPreferredOffer(preferFreeTrial: Boolean = true): ProductDetails.SubscriptionOfferDetails? {
    val offers = subscriptionOfferDetails ?: return null
    return if (preferFreeTrial) {
        offers.firstOrNull { it.hasFreeTrial() } ?: offers.firstOrNull()
    } else {
        offers.firstOrNull { !it.hasFreeTrial() } ?: offers.firstOrNull()
    }
}
