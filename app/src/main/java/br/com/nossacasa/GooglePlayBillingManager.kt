package br.com.nossacasa

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import java.security.MessageDigest

internal class GooglePlayBillingManager(
    context: Context,
    private val onProductsLoaded: (BillingResult, List<ProductDetails>) -> Unit,
    private val onRestoredPurchases: (BillingResult, List<Purchase>) -> Unit,
    private val onPurchaseEvents: (BillingResult, List<Purchase>?) -> Unit,
    private val onDisconnected: () -> Unit
) : PurchasesUpdatedListener {
    private val billingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    private var connecting = false

    fun connect() {
        if (billingClient.isReady || connecting) return
        connecting = true
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                connecting = false
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    onProductsLoaded(result, emptyList())
                    return
                }
                queryAllProductDetails()
                refreshOwnedPurchases()
            }

            override fun onBillingServiceDisconnected() {
                connecting = false
                onDisconnected()
            }
        })
    }

    private fun queryAllProductDetails() {
        val loaded = linkedMapOf<String, ProductDetails>()
        var completed = 0
        var successfulResult: BillingResult? = null
        var lastResult: BillingResult? = null

        fun finish(result: BillingResult, details: List<ProductDetails>) {
            loaded.putAll(details.associateBy { it.productId })
            completed++
            if (result.responseCode == BillingClient.BillingResponseCode.OK) successfulResult = result
            lastResult = result
            if (completed == 2) {
                val finalResult = successfulResult ?: lastResult ?: result
                onProductsLoaded(finalResult, loaded.values.toList())
            }
        }

        listOf(
            BillingClient.ProductType.INAPP to INAPP_PRODUCT_IDS,
            BillingClient.ProductType.SUBS to SUBS_PRODUCT_IDS
        ).forEach { (type, ids) ->
            val products = ids.map { id ->
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(id)
                    .setProductType(type)
                    .build()
            }
            val params = QueryProductDetailsParams.newBuilder().setProductList(products).build()
            billingClient.queryProductDetailsAsync(params) { queryResult, result ->
                finish(queryResult, result.productDetailsList)
            }
        }
    }

    fun launchPurchase(
        activity: Activity,
        productDetails: ProductDetails,
        obfuscatedAccountId: String
    ): BillingResult {
        val offerToken = productDetails.oneTimePurchaseOfferDetailsList
            ?.firstOrNull()
            ?.offerToken
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(productDetails)
            .apply { if (!offerToken.isNullOrBlank()) setOfferToken(offerToken) }
            .build()
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .setObfuscatedAccountId(obfuscatedAccountId)
            .build()
        return billingClient.launchBillingFlow(activity, flowParams)
    }

    fun launchSubscriptionPurchase(
        activity: Activity,
        productDetails: ProductDetails,
        basePlanId: String,
        obfuscatedAccountId: String
    ): BillingResult? {
        val offers = productDetails.subscriptionOfferDetails.orEmpty()
        val selectedOffer = offers.firstOrNull {
            it.basePlanId == basePlanId && it.offerId == null
        } ?: offers.firstOrNull { it.basePlanId == basePlanId }
        val offerToken = selectedOffer?.offerToken ?: return null
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(productDetails)
            .setOfferToken(offerToken)
            .build()
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .setObfuscatedAccountId(obfuscatedAccountId)
            .build()
        return billingClient.launchBillingFlow(activity, flowParams)
    }

    fun refreshOwnedPurchases() {
        if (!billingClient.isReady) return
        val purchases = mutableListOf<Purchase>()
        var completed = 0
        var successfulResult: BillingResult? = null
        var lastResult: BillingResult? = null

        fun finish(result: BillingResult, found: List<Purchase>) {
            purchases.addAll(found)
            completed++
            if (result.responseCode == BillingClient.BillingResponseCode.OK) successfulResult = result
            lastResult = result
            if (completed == 2) {
                val finalResult = successfulResult ?: lastResult ?: result
                onRestoredPurchases(finalResult, purchases.distinctBy { it.purchaseToken })
            }
        }

        listOf(BillingClient.ProductType.INAPP, BillingClient.ProductType.SUBS).forEach { type ->
            val params = QueryPurchasesParams.newBuilder().setProductType(type).build()
            billingClient.queryPurchasesAsync(params) { result, owned ->
                finish(result, owned)
            }
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        onPurchaseEvents.invoke(result, purchases)
    }

    fun close() {
        connecting = false
        billingClient.endConnection()
    }

    companion object {
        val INAPP_PRODUCT_IDS = listOf("nossa_casa_finance_insights")
        val SUBS_PRODUCT_IDS = listOf(
            "nossacasa_casal",
            "nossacasa_familia",
            "nossacasa_integrante_adicional"
        )
        val LEGACY_PRODUCT_IDS = listOf(
            "nossa_casa_casal_lifetime",
            "nossa_casa_familia_lifetime",
            "nossa_casa_seat_addon_lifetime"
        )
        val SUPPORTED_PRODUCT_IDS = INAPP_PRODUCT_IDS + SUBS_PRODUCT_IDS + LEGACY_PRODUCT_IDS
    }
}

internal fun obfuscatedPlayAccountId(userId: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(userId.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { byte -> "%02x".format(byte) }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
