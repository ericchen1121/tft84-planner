package io.github.ericchen1121.eightfold

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast

object WebViewTweaks {
    const val LIVE_URL = "https://ericchen1121.github.io/tft84-planner/#solver"
    const val ALLOWED_HOST = "ericchen1121.github.io"
    const val JS_BRIDGE_NAME = "EightfoldAndroid"

    /**
     * Injected into the live Eightfold web page to:
     * 1. Remove / hide CSV export UI and hero export tag as requested for Android.
     * 2. Make the 8 section tabs smoothly scrollable on mobile screens.
     * 3. Bridge navigator.clipboard.writeText to Android ClipboardManager so "Copy team code" works reliably inside overlay WebViews.
     * 4. Render an in-DOM custom <select> picker inside overlay WebViews (Android Service WebViews crash with BadTokenException if native <select> dialogs open without an Activity token).
     * 5. Provide a clean back-key helper to dismiss open pickers / <dialog> elements first.
     */
    fun buildEnhanceScript(useCustomSelect: Boolean): String = """
        (function() {
          try {
            if (!document.getElementById('eightfold-android-style')) {
              var style = document.createElement('style');
              style.id = 'eightfold-android-style';
              style.textContent = [
                '#export { display: none !important; visibility: hidden !important; pointer-events: none !important; }',
                '.hero-tags span:nth-child(3) { display: none !important; }',
                '.app-tabs { overflow-x: auto !important; -webkit-overflow-scrolling: touch; flex-wrap: nowrap !important; scrollbar-width: none; }',
                '.app-tabs::-webkit-scrollbar { display: none; }',
                '.app-tabs button { flex: 0 0 auto; }',
                'body { overscroll-behavior: contain; }',
                '#ef-select-backdrop { position: fixed; inset: 0; z-index: 2147483646; background: rgba(3,7,18,0.72); display: flex; align-items: center; justify-content: center; padding: 18px; }',
                '#ef-select-sheet { width: min(360px, 92vw); max-height: 72vh; display: flex; flex-direction: column; background: #101827; border: 1px solid #485a78; border-radius: 14px; overflow: hidden; box-shadow: 0 20px 60px rgba(0,0,0,0.65); }',
                '#ef-select-header { display: flex; align-items: center; justify-content: space-between; padding: 12px 14px; background: #151e30; border-bottom: 1px solid #29354b; color: #f7dfac; font-size: 13px; font-weight: 700; }',
                '#ef-select-close { background: transparent; border: 0; color: #dce4f3; font-size: 20px; line-height: 1; padding: 2px 6px; }',
                '#ef-select-list { overflow-y: auto; -webkit-overflow-scrolling: touch; padding: 6px; }',
                '.ef-select-opt { display: block; width: 100%; text-align: left; padding: 11px 12px; margin: 2px 0; border-radius: 8px; border: 1px solid transparent; background: transparent; color: #eff3ff; font-size: 13px; }',
                '.ef-select-opt.active { background: #1e2d49; border-color: #eecb82; color: #f7dfac; font-weight: 700; }',
                '.ef-select-opt:disabled { opacity: 0.4; }'
              ].join('\n');
              (document.head || document.documentElement).appendChild(style);
            }

            var exportBtn = document.getElementById('export');
            if (exportBtn) {
              exportBtn.hidden = true;
              exportBtn.disabled = true;
              exportBtn.setAttribute('aria-hidden', 'true');
            }

            if (window.EightfoldAndroid && !window.__eightfoldClipboardPatched) {
              window.__eightfoldClipboardPatched = true;
              var nativeWrite = function(text) {
                try {
                  window.EightfoldAndroid.copyText(String(text || ''));
                  return Promise.resolve();
                } catch (err) {
                  return Promise.reject(err);
                }
              };
              try {
                if (navigator.clipboard && typeof navigator.clipboard.writeText === 'function') {
                  navigator.clipboard.writeText = nativeWrite;
                } else {
                  Object.defineProperty(navigator, 'clipboard', {
                    value: { writeText: nativeWrite },
                    configurable: true
                  });
                }
              } catch (e) {
                try {
                  Object.defineProperty(navigator, 'clipboard', {
                    value: { writeText: nativeWrite },
                    configurable: true
                  });
                } catch (_) {}
              }
            }

            window.__eightfoldCloseSelect = function() {
              var existing = document.getElementById('ef-select-backdrop');
              if (existing) {
                existing.remove();
                return true;
              }
              return false;
            };

            if ($useCustomSelect && !window.__eightfoldSelectPatched) {
              window.__eightfoldSelectPatched = true;
              var openCustomSelect = function(selectEl) {
                window.__eightfoldCloseSelect();
                var backdrop = document.createElement('div');
                backdrop.id = 'ef-select-backdrop';
                backdrop.addEventListener('click', function(ev) {
                  if (ev.target === backdrop) window.__eightfoldCloseSelect();
                });

                var sheet = document.createElement('div');
                sheet.id = 'ef-select-sheet';

                var header = document.createElement('div');
                header.id = 'ef-select-header';
                var title = document.createElement('span');
                title.textContent = selectEl.getAttribute('aria-label') || 'Select';
                var closeBtn = document.createElement('button');
                closeBtn.id = 'ef-select-close';
                closeBtn.type = 'button';
                closeBtn.textContent = '×';
                closeBtn.addEventListener('click', window.__eightfoldCloseSelect);
                header.appendChild(title);
                header.appendChild(closeBtn);

                var list = document.createElement('div');
                list.id = 'ef-select-list';
                var opts = Array.prototype.slice.call(selectEl.options || []);
                var activeBtn = null;
                opts.forEach(function(opt) {
                  var btn = document.createElement('button');
                  btn.type = 'button';
                  btn.className = 'ef-select-opt' + (opt.value === selectEl.value ? ' active' : '');
                  btn.textContent = opt.textContent || opt.label || opt.value;
                  btn.disabled = !!opt.disabled;
                  btn.addEventListener('click', function() {
                    var changed = selectEl.value !== opt.value;
                    selectEl.value = opt.value;
                    window.__eightfoldCloseSelect();
                    if (changed) {
                      selectEl.dispatchEvent(new Event('input', { bubbles: true }));
                      selectEl.dispatchEvent(new Event('change', { bubbles: true }));
                    }
                  });
                  if (opt.value === selectEl.value) activeBtn = btn;
                  list.appendChild(btn);
                });

                sheet.appendChild(header);
                sheet.appendChild(list);
                backdrop.appendChild(sheet);
                document.body.appendChild(backdrop);
                if (activeBtn && typeof activeBtn.scrollIntoView === 'function') {
                  activeBtn.scrollIntoView({ block: 'center' });
                }
              };

              document.addEventListener('mousedown', function(e) {
                var sel = e.target && e.target.closest ? e.target.closest('select') : null;
                if (!sel || sel.disabled) return;
                e.preventDefault();
                e.stopPropagation();
                openCustomSelect(sel);
              }, true);

              document.addEventListener('click', function(e) {
                var sel = e.target && e.target.closest ? e.target.closest('select') : null;
                if (!sel || sel.disabled) return;
                e.preventDefault();
                e.stopPropagation();
                if (!document.getElementById('ef-select-backdrop')) {
                  openCustomSelect(sel);
                }
              }, true);
            }

            window.__eightfoldHandleBack = function() {
              if (window.__eightfoldCloseSelect && window.__eightfoldCloseSelect()) {
                return true;
              }
              var openDialogs = document.querySelectorAll('dialog[open]');
              if (openDialogs && openDialogs.length > 0) {
                openDialogs[openDialogs.length - 1].close();
                return true;
              }
              return false;
            };
          } catch (e) {}
        })();
    """.trimIndent()

    class AndroidJsBridge(
        private val context: Context,
        private val onCollapseRequested: (() -> Unit)? = null
    ) {
        private val mainHandler = Handler(Looper.getMainLooper())

        @JavascriptInterface
        fun copyText(text: String) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("TFT Team Code", text))
            mainHandler.post {
                Toast.makeText(context, R.string.toast_copied, Toast.LENGTH_SHORT).show()
            }
        }

        @JavascriptInterface
        fun collapseOverlay() {
            onCollapseRequested?.let { callback ->
                mainHandler.post { callback() }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun configureWebView(
        webView: WebView,
        context: Context,
        useCustomSelect: Boolean = true,
        onPageLoading: (Boolean) -> Unit,
        onLoadError: (String?) -> Unit,
        onCollapseRequested: (() -> Unit)? = null
    ) {
        val enhanceScript = buildEnhanceScript(useCustomSelect)
        webView.setBackgroundColor(Color.parseColor("#090D17"))
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
            displayZoomControls = false
            setSupportZoom(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            mediaPlaybackRequiresUserGesture = true
        }

        webView.addJavascriptInterface(AndroidJsBridge(context, onCollapseRequested), JS_BRIDGE_NAME)
        webView.webChromeClient = object : WebChromeClient() {
            override fun onJsAlert(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?
            ): Boolean {
                if (!message.isNullOrBlank()) {
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
                result?.confirm()
                return true
            }

            override fun onJsConfirm(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?
            ): Boolean {
                result?.confirm()
                return true
            }
        }

        webView.webViewClient = object : WebViewClient() {
            private var mainFrameFailed = false

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri: Uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: return false
                if (scheme != "http" && scheme != "https") {
                    return true
                }
                if (uri.host.equals(ALLOWED_HOST, ignoreCase = true)) {
                    return false
                }
                // Open external reference links (MetaTFT / tactics.tools) in system browser.
                try {
                    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                } catch (_: Exception) {
                }
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                mainFrameFailed = false
                onLoadError(null)
                onPageLoading(true)
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
                view?.evaluateJavascript(enhanceScript, null)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                onPageLoading(false)
                if (!mainFrameFailed) {
                    view?.evaluateJavascript(enhanceScript, null)
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    mainFrameFailed = true
                    onPageLoading(false)
                    onLoadError(error?.description?.toString())
                }
            }
        }
    }
}
