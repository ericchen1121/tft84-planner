package io.github.ericchen1121.eightfold

import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import io.github.ericchen1121.eightfold.databinding.ActivityFullscreenBinding

class FullscreenActivity : AppCompatActivity() {

    private lateinit var binding: ActivityFullscreenBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFullscreenBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WebViewTweaks.configureWebView(
            webView = binding.fsWebview,
            context = this,
            onPageLoading = { loading ->
                binding.fsProgress.visibility = if (loading) View.VISIBLE else View.GONE
            },
            onLoadError = { err ->
                if (err != null) {
                    binding.fsErrorDetail.text = "${getString(R.string.error_load_desc)}\n($err)"
                    binding.fsErrorView.visibility = View.VISIBLE
                } else {
                    binding.fsErrorView.visibility = View.GONE
                }
            }
        )

        binding.btnBackHome.setOnClickListener { finish() }
        binding.btnFsReload.setOnClickListener { reloadPage() }
        binding.btnFsRetry.setOnClickListener { reloadPage() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                binding.fsWebview.evaluateJavascript(
                    "window.__eightfoldHandleBack ? window.__eightfoldHandleBack() : false"
                ) { result ->
                    if (result == "true") return@evaluateJavascript
                    if (binding.fsWebview.canGoBack()) {
                        binding.fsWebview.goBack()
                    } else {
                        finish()
                    }
                }
            }
        })

        binding.fsWebview.loadUrl(WebViewTweaks.LIVE_URL)
    }

    private fun reloadPage() {
        binding.fsErrorView.visibility = View.GONE
        if (binding.fsWebview.url.isNullOrBlank()) {
            binding.fsWebview.loadUrl(WebViewTweaks.LIVE_URL)
        } else {
            binding.fsWebview.reload()
        }
    }

    override fun onDestroy() {
        binding.fsWebview.apply {
            stopLoading()
            removeJavascriptInterface(WebViewTweaks.JS_BRIDGE_NAME)
            destroy()
        }
        super.onDestroy()
    }
}
