package com.notes.handwriting.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BillingUiStatus(
    val isUnlocked: Boolean = false,
    val formattedPrice: String = PlayBillingManager.FALLBACK_PRICE_GBP,
    val isConnecting: Boolean = false,
    val isPurchasePending: Boolean = false,
    val statusMessage: String? = null
)

/**
 * Manages the one-time £1.00 lifetime unlock in-app product via Google Play Billing.
 * Keeps cached unlock state offline-first while syncing & acknowledging purchases with Google Play.
 */
class PlayBillingManager(
    context: Context,
    private val onLifetimeUnlocked: suspend () -> Unit
) : PurchasesUpdatedListener {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _status = MutableStateFlow(BillingUiStatus())
    val status: StateFlow<BillingUiStatus> = _status.asStateFlow()

    @Volatile
    private var productDetails: ProductDetails? = null

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .build()

    fun startConnection() {
        if (billingClient.isReady) {
            queryProductDetails()
            queryExistingPurchases(showRestoreFeedback = false)
            return
        }
        _status.update { it.copy(isConnecting = true) }
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                _status.update { it.copy(isConnecting = false) }
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    queryProductDetails()
                    queryExistingPurchases(showRestoreFeedback = false)
                } else {
                    Log.w(TAG, "Billing setup unavailable: ${result.responseCode} ${result.debugMessage}")
                }
            }

            override fun onBillingServiceDisconnected() {
                _status.update { it.copy(isConnecting = false) }
            }
        })
    }

    fun refreshPurchases(showRestoreFeedback: Boolean = false) {
        if (!billingClient.isReady) {
            startConnection()
            if (showRestoreFeedback) {
                _status.update { it.copy(statusMessage = "Connecting to Google Play...") }
            }
            return
        }
        queryProductDetails()
        queryExistingPurchases(showRestoreFeedback = showRestoreFeedback)
    }

    fun launchUnlockPurchase(activity: Activity) {
        if (!billingClient.isReady) {
            startConnection()
            _status.update {
                it.copy(statusMessage = "Google Play Billing is not ready yet. Please try again in a moment.")
            }
            return
        }
        val details = productDetails
        if (details == null) {
            queryProductDetails()
            _status.update {
                it.copy(statusMessage = "Unlock product is not available yet on Google Play. Check your connection and try again.")
            }
            return
        }

        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .build()
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .build()

        val result = billingClient.launchBillingFlow(activity, flowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _status.update {
                it.copy(statusMessage = "Unable to start Google Play checkout (${result.debugMessage}).")
            }
        }
    }

    fun clearStatusMessage() {
        _status.update { it.copy(statusMessage = null) }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases?.forEach { handlePurchase(it) }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _status.update { it.copy(statusMessage = null) }
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                queryExistingPurchases(showRestoreFeedback = true)
            }
            else -> {
                _status.update {
                    it.copy(statusMessage = "Purchase did not complete: ${result.debugMessage}")
                }
            }
        }
    }

    private fun queryProductDetails() {
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(PRODUCT_ID_LIFETIME_UNLOCK)
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(listOf(product))
            .build()

        billingClient.queryProductDetailsAsync(params) { result, detailsList ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val match = detailsList.firstOrNull { it.productId == PRODUCT_ID_LIFETIME_UNLOCK }
                productDetails = match
                val price = match?.oneTimePurchaseOfferDetails?.formattedPrice
                if (!price.isNullOrBlank()) {
                    _status.update { it.copy(formattedPrice = price) }
                }
            }
        }
    }

    private fun queryExistingPurchases(showRestoreFeedback: Boolean) {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        billingClient.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                if (showRestoreFeedback) {
                    _status.update {
                        it.copy(statusMessage = "Could not check Google Play purchases right now.")
                    }
                }
                return@queryPurchasesAsync
            }
            val matching = purchases.filter { it.products.contains(PRODUCT_ID_LIFETIME_UNLOCK) }
            if (matching.isEmpty()) {
                if (showRestoreFeedback) {
                    _status.update { it.copy(statusMessage = "No previous purchase found for this Google account.") }
                }
                return@queryPurchasesAsync
            }
            matching.forEach { handlePurchase(it) }
        }
    }

    private fun handlePurchase(purchase: Purchase) {
        if (!purchase.products.contains(PRODUCT_ID_LIFETIME_UNLOCK)) return
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> {
                if (!purchase.isAcknowledged) {
                    val ackParams = AcknowledgePurchaseParams.newBuilder()
                        .setPurchaseToken(purchase.purchaseToken)
                        .build()
                    billingClient.acknowledgePurchase(ackParams) { ackResult ->
                        if (ackResult.responseCode == BillingClient.BillingResponseCode.OK) {
                            grantLifetimeUnlock()
                        } else {
                            Log.e(TAG, "Failed to acknowledge purchase: ${ackResult.responseCode}")
                        }
                    }
                } else {
                    grantLifetimeUnlock()
                }
            }
            Purchase.PurchaseState.PENDING -> {
                _status.update {
                    it.copy(
                        isPurchasePending = true,
                        statusMessage = "Payment pending. Quick Notebook will unlock automatically once Google Play confirms payment."
                    )
                }
            }
        }
    }

    private fun grantLifetimeUnlock() {
        _status.update {
            it.copy(
                isUnlocked = true,
                isPurchasePending = false,
                statusMessage = null
            )
        }
        scope.launch {
            runCatching { onLifetimeUnlocked() }
                .onFailure { Log.e(TAG, "Failed to persist unlock entitlement", it) }
        }
    }

    companion object {
        private const val TAG = "PlayBillingManager"
        const val PRODUCT_ID_LIFETIME_UNLOCK = "quick_notebook_lifetime_unlock"
        const val FALLBACK_PRICE_GBP = "£1.00"
    }
}
