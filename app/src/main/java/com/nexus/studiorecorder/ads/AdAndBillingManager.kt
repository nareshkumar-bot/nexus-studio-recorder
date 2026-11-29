package com.nexus.studiorecorder.ads

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.android.billingclient.api.*
import com.google.android.gms.ads.*
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.nexus.studiorecorder.BuildConfig
import com.nexus.studiorecorder.data.AppPrefs
import kotlinx.coroutines.flow.MutableStateFlow

object AdManager {
    private val BANNER_ID = if (BuildConfig.DEBUG)
        "ca-app-pub-3940256099942544/6300978111" else "ca-app-pub-7705697526952219/1654160616"
    private val INTERSTITIAL_ID = if (BuildConfig.DEBUG)
        "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-7705697526952219/5980097636"

    private var interstitialAd: InterstitialAd? = null
    private var lastShownMs = 0L
    private const val COOLDOWN_MS = 180_000L

    fun init(context: Context) {
        MobileAds.initialize(context) {}
        preloadInterstitial(context)
    }

    fun preloadInterstitial(context: Context) {
        if (AppPrefs(context).isAdFree()) return
        InterstitialAd.load(context, INTERSTITIAL_ID, AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) { interstitialAd = ad }
                override fun onAdFailedToLoad(err: LoadAdError) { interstitialAd = null }
            })
    }

    fun showInterstitialIfReady(activity: Activity) {
        if (AppPrefs(activity).isAdFree()) return
        val now = System.currentTimeMillis()
        if (now - lastShownMs < COOLDOWN_MS) return
        val ad = interstitialAd ?: run { preloadInterstitial(activity); return }
        lastShownMs = now; interstitialAd = null
        ad.show(activity); preloadInterstitial(activity)
    }

    @Composable
    fun BannerBar(isAdFree: Boolean) {
        if (isAdFree) return
        AndroidView(modifier = Modifier.fillMaxWidth(), factory = { ctx ->
            AdView(ctx).apply { setAdSize(AdSize.BANNER); adUnitId = BANNER_ID; loadAd(AdRequest.Builder().build()) }
        })
    }
}
class BillingHelper(
    private val context: Context,
    private val onAdFreeChanged: (Boolean) -> Unit
) : PurchasesUpdatedListener {

    companion object {
        const val SUB_REMOVE_ADS_59 = "nexus_remove_ads_59"
        val localizedPrice = MutableStateFlow("₹59/mo")

        fun openManageSubscription(context: Context) {
            val uri = Uri.parse("https://play.google.com/store/account/subscriptions?sku=$SUB_REMOVE_ADS_59&package=${context.packageName}")
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var retryDelayMs = 2000L
    private var cachedProduct: ProductDetails? = null

    private val billingClient: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().enablePrepaidPlans().build())
        .build()

    fun connect() {
        if (billingClient.isReady) { queryActiveSubs(); fetchProductDetails(); return }
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(res: BillingResult) {
                if (res.responseCode == BillingClient.BillingResponseCode.OK) {
                    retryDelayMs = 2000L; queryActiveSubs(); fetchProductDetails()
                }
            }
            override fun onBillingServiceDisconnected() {
                mainHandler.postDelayed({ connect() }, retryDelayMs)
                retryDelayMs = (retryDelayMs * 2).coerceAtMost(30_000L)
            }
        })
    }

    fun disconnect() { try { billingClient.endConnection() } catch (_: Exception) {} }

    private fun fetchProductDetails() {
        val params = QueryProductDetailsParams.newBuilder().setProductList(listOf(
            QueryProductDetailsParams.Product.newBuilder().setProductId(SUB_REMOVE_ADS_59).setProductType(BillingClient.ProductType.SUBS).build()
        )).build()
        billingClient.queryProductDetailsAsync(params) { res, list ->
            val prod = list.productDetailsList.firstOrNull()
            if (res.responseCode == BillingClient.BillingResponseCode.OK && prod != null) {
                cachedProduct = prod
                val price = prod.subscriptionOfferDetails?.firstOrNull()?.pricingPhases?.pricingPhaseList?.firstOrNull()?.formattedPrice
                if (!price.isNullOrBlank()) localizedPrice.value = "$price/mo"
            }
        }
    }

    fun queryActiveSubs() {
        if (!billingClient.isReady) return
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
        billingClient.queryPurchasesAsync(params) { res, purchases ->
            if (res.responseCode == BillingClient.BillingResponseCode.OK) {
                val active = purchases.any { it.products.contains(SUB_REMOVE_ADS_59) && it.purchaseState == Purchase.PurchaseState.PURCHASED }
                AppPrefs(context).setAdFree(active)
                mainHandler.post { onAdFreeChanged(active) }
                purchases.filter { !it.isAcknowledged && it.purchaseState == Purchase.PurchaseState.PURCHASED }.forEach { acknowledge(it) }
            }
        }
    }

    fun launchSubscribe(activity: Activity) {
        val prod = cachedProduct
        val offer = prod?.subscriptionOfferDetails?.firstOrNull()?.offerToken
        if (billingClient.isReady && prod != null && offer != null) {
            val flow = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(
                BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(prod).setOfferToken(offer).build()
            )).build()
            billingClient.launchBillingFlow(activity, flow)
        } else {
            Toast.makeText(activity, "Subscription will activate once published on Google Play Console!", Toast.LENGTH_LONG).show()
            connect()
        }
    }

    override fun onPurchasesUpdated(res: BillingResult, purchases: MutableList<Purchase>?) {
        when (res.responseCode) {
            BillingClient.BillingResponseCode.OK -> purchases?.forEach { p ->
                when (p.purchaseState) {
                    Purchase.PurchaseState.PURCHASED -> {
                        acknowledge(p); AppPrefs(context).setAdFree(true)
                        mainHandler.post { onAdFreeChanged(true); Toast.makeText(context, "Ad-Free Pro Activated!", Toast.LENGTH_LONG).show() }
                    }
                    Purchase.PurchaseState.PENDING -> mainHandler.post {
                        Toast.makeText(context, "Payment pending — Pro will activate once confirmed.", Toast.LENGTH_LONG).show()
                    }
                }
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> queryActiveSubs()
            BillingClient.BillingResponseCode.USER_CANCELED -> mainHandler.post { Toast.makeText(context, "Purchase cancelled", Toast.LENGTH_SHORT).show() }
            else -> mainHandler.post { Toast.makeText(context, "Billing error: ${res.debugMessage}", Toast.LENGTH_SHORT).show() }
        }
    }

    private fun acknowledge(purchase: Purchase) {
        billingClient.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()) {}
    }
}
