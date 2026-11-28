package com.nexus.studiorecorder.ads

import android.app.Activity
import android.content.Context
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

object AdManager {
    private val BANNER_ID = if (BuildConfig.DEBUG)
        "ca-app-pub-3940256099942544/6300978111" else "ca-app-pub-7705697526952219/1654160616"
    private val INTERSTITIAL_ID = if (BuildConfig.DEBUG)
        "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-7705697526952219/5980097636"

    private var interstitialAd: InterstitialAd? = null
    private var lastShownMs = 0L
    private const val COOLDOWN_MS = 180_000L // 3 min gap so users never get annoyed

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
        lastShownMs = now
        interstitialAd = null
        ad.show(activity)
        preloadInterstitial(activity)
    }

    @Composable
    fun BannerBar(isAdFree: Boolean) {
        if (isAdFree) return
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { ctx ->
                AdView(ctx).apply {
                    setAdSize(AdSize.BANNER)
                    adUnitId = BANNER_ID
                    loadAd(AdRequest.Builder().build())
                }
            }
        )
    }
}
class BillingHelper(
    private val context: Context,
    private val onAdFreeChanged: (Boolean) -> Unit
) : PurchasesUpdatedListener {

    companion object {
        const val SUB_REMOVE_ADS_59 = "nexus_remove_ads_59"
    }

    private val billingClient: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().enablePrepaidPlans().build())
        .build()

    fun connect() {
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(res: BillingResult) {
                if (res.responseCode == BillingClient.BillingResponseCode.OK) queryActiveSubs()
            }
            override fun onBillingServiceDisconnected() {}
        })
    }

    fun queryActiveSubs() {
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
        billingClient.queryPurchasesAsync(params) { res, purchases ->
            if (res.responseCode == BillingClient.BillingResponseCode.OK) {
                val active = purchases.any { it.products.contains(SUB_REMOVE_ADS_59) && it.purchaseState == Purchase.PurchaseState.PURCHASED }
                AppPrefs(context).setAdFree(active)
                onAdFreeChanged(active)
                purchases.filter { !it.isAcknowledged && it.purchaseState == Purchase.PurchaseState.PURCHASED }
                    .forEach { acknowledge(it) }
            }
        }
    }

    fun launchSubscribe(activity: Activity) {
        if (!billingClient.isReady) {
            Toast.makeText(activity, "Play Store billing connecting... try again.", Toast.LENGTH_SHORT).show()
            connect(); return
        }
        val prodList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(SUB_REMOVE_ADS_59)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder().setProductList(prodList).build()
        billingClient.queryProductDetailsAsync(params) { res, detailsList ->
            val product = detailsList.firstOrNull()
            val offerToken = product?.subscriptionOfferDetails?.firstOrNull()?.offerToken
            if (res.responseCode == BillingClient.BillingResponseCode.OK && product != null && offerToken != null) {
                val flowParams = BillingFlowParams.newBuilder()
                    .setProductDetailsParamsList(listOf(
                        BillingFlowParams.ProductDetailsParams.newBuilder()
                            .setProductDetails(product).setOfferToken(offerToken).build()
                    )).build()
                billingClient.launchBillingFlow(activity, flowParams)
            } else {
                activity.runOnUiThread {
                    Toast.makeText(activity, "₹59 Plan will activate once published on Play Store!", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onPurchasesUpdated(res: BillingResult, purchases: MutableList<Purchase>?) {
        if (res.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            purchases.forEach { p ->
                if (p.purchaseState == Purchase.PurchaseState.PURCHASED) {
                    acknowledge(p)
                    AppPrefs(context).setAdFree(true)
                    onAdFreeChanged(true)
                }
            }
        }
    }

    private fun acknowledge(purchase: Purchase) {
        val ack = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
        billingClient.acknowledgePurchase(ack) {}
    }
}
