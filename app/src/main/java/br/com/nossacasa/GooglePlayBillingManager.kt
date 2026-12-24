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
                val products = PRODUCT_IDS.map { id ->
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(id)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                }
                val query = QueryProductDetailsParams.newBuilder()
                    .setProductList(products)
                    .build()
                billingClient.queryProductDetailsAsync(query) { queryResult, details ->
                    onProductsLoaded(queryResult, details.productDetailsList)
                    if (queryResult.responseCode == BillingClient.BillingResponseCode.OK) {
                        val ownedQuery = QueryPurchasesParams.newBuilder()
                            .setProductType(BillingClient.ProductType.INAPP)
                            .build()
                        billingClient.queryPurchasesAsync(ownedQuery) { ownedResult, purchases ->
                            onRestoredPurchases(ownedResult, purchases)
                        }
                    }
                }
            }

            override fun onBillingServiceDisconnected() {
                connecting = false
                onDisconnected()
            }
        })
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
            .apply {
                if (!offerToken.isNullOrBlank()) setOfferToken(offerToken)
            }
            .build()
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .setObfuscatedAccountId(obfuscatedAccountId)
            .build()
        return billingClient.launchBillingFlow(activity, flowParams)
    }

    fun refreshOwnedPurchases() {
        if (!billingClient.isReady) return
        val query = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        billingClient.queryPurchasesAsync(query) { result, purchases ->
            onRestoredPurchases(result, purchases)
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
        val PRODUCT_IDS = listOf(
            "nossa_casa_casal_lifetime",
            "nossa_casa_familia_lifetime",
            "nossa_casa_seat_addon_lifetime",
            "nossa_casa_finance_insights"
        )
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
