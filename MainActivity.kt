package com.nagina.blocks

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var rootContainer: FrameLayout
    private var bannerAdView: AdView? = null
    private var interstitialAd: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null

    companion object {
        // Google OFFICIAL Test IDs (Safe for testing)
        const val BANNER_ID = "ca-app-pub-3940256099942544/6300978111"
        const val INTERSTITIAL_ID = "ca-app-pub-3940256099942544/1033173712"
        const val REWARDED_ID = "ca-app-pub-3940256099942544/5224354917"
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        rootContainer = FrameLayout(this)
        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webViewClient = WebViewClient()
            addJavascriptInterface(AndroidAdsBridge(), "AndroidAds")
        }

        rootContainer.addView(
            webView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        setContentView(rootContainer)

        MobileAds.initialize(this) {
            runOnUiThread {
                loadInterstitial()
                loadRewarded()
                showBanner("bottom")
            }
        }

        // Put your exported nagina-blocks-admob.html inside app/src/main/assets/index.html
        webView.loadUrl("file:///android_asset/index.html")
    }

    private fun showBanner(position: String) {
        if (bannerAdView != null) {
            bannerAdView?.visibility = View.VISIBLE
            return
        }
        val adView = AdView(this).apply {
            setAdSize(AdSize.BANNER)
            adUnitId = BANNER_ID
        }
        val gravity = if (position == "top") Gravity.TOP else Gravity.BOTTOM
        val params = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            gravity or Gravity.CENTER_HORIZONTAL
        )
        rootContainer.addView(adView, params)
        adView.loadAd(AdRequest.Builder().build())
        bannerAdView = adView
    }

    private fun hideBanner() {
        bannerAdView?.visibility = View.GONE
    }

    private fun loadInterstitial() {
        InterstitialAd.load(
            this,
            INTERSTITIAL_ID,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                    ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                        override fun onAdDismissedFullScreenContent() {
                            interstitialAd = null
                            loadInterstitial()
                        }
                        override fun onAdFailedToShowFullScreenContent(error: AdError) {
                            interstitialAd = null
                            loadInterstitial()
                        }
                    }
                }
                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialAd = null
                }
            }
        )
    }

    private fun loadRewarded() {
        RewardedAd.load(
            this,
            REWARDED_ID,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad
                }
                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewardedAd = null
                }
            }
        )
    }

    private fun notifyRewardResult(status: String) {
        webView.post {
            webView.evaluateJavascript("window.__reward && window.__reward('$status');", null)
        }
    }

    inner class AndroidAdsBridge {
        @JavascriptInterface
        fun showBanner(pos: String) {
            runOnUiThread { this@MainActivity.showBanner(pos) }
        }

        @JavascriptInterface
        fun hideBanner() {
            runOnUiThread { this@MainActivity.hideBanner() }
        }

        @JavascriptInterface
        fun loadInter() {
            runOnUiThread { loadInterstitial() }
        }

        @JavascriptInterface
        fun interReady(): Boolean = interstitialAd != null

        @JavascriptInterface
        fun showInter() {
            runOnUiThread {
                val ad = interstitialAd
                if (ad != null) ad.show(this@MainActivity) else loadInterstitial()
            }
        }

        @JavascriptInterface
        fun loadReward() {
            runOnUiThread { loadRewarded() }
        }

        @JavascriptInterface
        fun showReward() {
            runOnUiThread {
                val ad = rewardedAd
                if (ad == null) {
                    notifyRewardResult("fail")
                    loadRewarded()
                    return@runOnUiThread
                }
                var earned = false
                ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                    override fun onAdDismissedFullScreenContent() {
                        rewardedAd = null
                        notifyRewardResult(if (earned) "ok" else "dismissed")
                        loadRewarded()
                    }
                    override fun onAdFailedToShowFullScreenContent(error: AdError) {
                        rewardedAd = null
                        notifyRewardResult("fail")
                        loadRewarded()
                    }
                }
                ad.show(this@MainActivity) { _ ->
                    earned = true
                }
            }
        }
    }

    override fun onDestroy() {
        bannerAdView?.destroy()
        super.onDestroy()
    }
}