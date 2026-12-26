package br.com.nossacasa

import android.app.Activity
import android.content.Context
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
import java.security.MessageDigest

/**
 * Google Play subscription transport.
 *
 * A purchase is only reported to the app here. The caller must send its purchaseToken
 * to the trusted backend, grant access only after server verification, and then call
 * acknowledgeVerifiedPurchase().
 */
internal class GooglePlaySubscriptions(
    context: Context,
    private val onPurchaseReceived: (Purchase) -> Unit
) : PurchasesUpdatedListener {

    companion object {
        const val PRODUCT_COUPLE = "nossacasa_casal"
        const val PRODUCT_FAMILY = "nossacasa_familia"
        const val PRODUCT_EXTRA_MEMBER = "nossacasa_integrante_adicional"
        const val BASE_PLAN_MONTHLY = "mensal"
        const val BASE_PLAN_YEARLY = "anual"
    }

    private val billingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    fun connect(onConnected: (Boolean, String?) -> Unit) {
        if (billingClient.isReady) {
            onConnected(true, null)
            return
        }
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                onConnected(
                    result.responseCode == BillingClient.BillingResponseCode.OK,
                    result.debugMessage.takeIf { result.responseCode != BillingClient.BillingResponseCode.OK }
                )
            }

            override fun onBillingServiceDisconnected() {
                // BillingClient automatically reconnects on the next API call.
            }
        })
    }

    fun querySubscriptions(
        productIds: List<String>,
        onResult: (BillingResult, List<ProductDetails>) -> Unit
    ) {
        val products = productIds.distinct().map { id ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(id)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        }
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(products)
            .build()
        billingClient.queryProductDetailsAsync(params) { result, queryResult ->
            onResult(result, queryResult.productDetailsList)
        }
    }

    fun launchSubscription(
        activity: Activity,
        productDetails: ProductDetails,
        basePlanId: String,
        userId: String
    ): BillingResult {
        val offer = productDetails.subscriptionOfferDetails
            ?.firstOrNull { it.basePlanId == basePlanId }
            ?: return BillingResult.newBuilder()
                .setResponseCode(BillingClient.BillingResponseCode.ITEM_UNAVAILABLE)
                .setDebugMessage("Plano-base não encontrado: $basePlanId")
                .build()

        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(productDetails)
            .setOfferToken(offer.offerToken)
            .build()
        val obfuscatedAccountId = MessageDigest.getInstance("SHA-256")
            .digest(userId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val flowParams = BillingFlowParams.newBuilder()
            .setObfuscatedAccountId(obfuscatedAccountId)
            .setProductDetailsParamsList(listOf(productParams))
            .build()
        return billingClient.launchBillingFlow(activity, flowParams)
    }

    fun queryOwnedSubscriptions(onResult: (BillingResult, List<Purchase>) -> Unit) {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        billingClient.queryPurchasesAsync(params) { result, purchases ->
            onResult(result, purchases)
        }
    }

    fun acknowledgeVerifiedPurchase(
        purchase: Purchase,
        onResult: (BillingResult) -> Unit
    ) {
        if (purchase.isAcknowledged) {
            onResult(
                BillingResult.newBuilder()
                    .setResponseCode(BillingClient.BillingResponseCode.OK)
                    .setDebugMessage("Compra já confirmada.")
                    .build()
            )
            return
        }
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        billingClient.acknowledgePurchase(params, onResult)
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        if (result.responseCode == BillingClient.BillingResponseCode.OK) {
            purchases.orEmpty()
                .filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                .forEach(onPurchaseReceived)
        }
    }

    fun close() {
        billingClient.endConnection()
    }
}
