package com.voicelocker.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.*
import com.voicelocker.app.data.local.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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

    private val _isPremium = MutableStateFlow(Store.isPremiumUser)
    val isPremium: StateFlow<Boolean> = _isPremium.asStateFlow()

    // Map of product ID (e.g., "weekly", "monthly", "yearly") to queried ProductDetails
    private val _productDetailsMap = MutableStateFlow<Map<String, ProductDetails>>(emptyMap())
    val productDetailsMap: StateFlow<Map<String, ProductDetails>> = _productDetailsMap.asStateFlow()

    private val _isBillingReady = MutableStateFlow(false)
    val isBillingReady: StateFlow<Boolean> = _isBillingReady.asStateFlow()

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

    private fun startBillingConnection() {
        if (!billingClient.isReady) {
            billingClient.startConnection(this)
        }
    }

    override fun onBillingSetupFinished(billingResult: BillingResult) {
        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            Log.d(TAG, "Billing setup finished successfully")
            _isBillingReady.value = true
            querySubscriptions()
            queryPurchases()
        } else {
            Log.e(TAG, "Billing setup failed with response code: ${billingResult.responseCode} - ${billingResult.debugMessage}")
            _isBillingReady.value = false
        }
    }

    override fun onBillingServiceDisconnected() {
        Log.w(TAG, "Billing service disconnected, attempting reconnection...")
        _isBillingReady.value = false
        // Reconnect on disconnect
        startBillingConnection()
    }

    /**
     * Query subscription products configured in Google Play Console.
     */
    fun querySubscriptions() {
        if (!billingClient.isReady) {
            startBillingConnection()
            return
        }

        val productList = SUBSCRIPTION_PRODUCT_IDS.map { productId ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(productId)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        }

        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { billingResult, detailsList ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                Log.d(TAG, "Successfully fetched ${detailsList.size} subscription product details")
                val map = detailsList.associateBy { it.productId }
                _productDetailsMap.value = map
            } else {
                Log.e(TAG, "queryProductDetailsAsync failed: ${billingResult.responseCode} - ${billingResult.debugMessage}")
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
        if (!billingClient.isReady) {
            startBillingConnection()
            onFailure("Google Play Billing is connecting. Please try again.")
            return
        }

        val productDetails = _productDetailsMap.value[productId]
        if (productDetails == null) {
            Log.w(TAG, "ProductDetails not found for $productId, attempting refresh...")
            querySubscriptions()
            onFailure("Subscription details loading. Please try again.")
            return
        }

        val offerToken = selectedOfferToken
            ?: productDetails.subscriptionOfferDetails?.firstOrNull()?.offerToken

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
                if (!purchases.isNullOrEmpty()) {
                    purchases.forEach { purchase ->
                        handlePurchase(purchase)
                    }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                Log.d(TAG, "Purchase canceled by user")
            }
            else -> {
                Log.e(TAG, "onPurchasesUpdated error: ${billingResult.responseCode} - ${billingResult.debugMessage}")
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
        const val PRODUCT_START_WEEKLY_TRIAL = "weekly_trail_subscription"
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
