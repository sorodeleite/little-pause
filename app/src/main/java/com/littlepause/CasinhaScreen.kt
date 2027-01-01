package com.littlepause

import android.content.Intent
import android.graphics.Bitmap
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

/*
 * a casinha é a cópia local do site, dentro do app (assets/casinha),
 * traduzida pra pt-br. funciona offline e o estado dela (diário,
 * quartinho) fica guardado no aparelho.
 */

private const val CASINHA_URL = "file:///android_asset/casinha/index.html"

@Composable
internal fun CasinhaScreen(active: Boolean) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }

    // o voltar do Android passeia pelo site antes de sair da aba
    BackHandler(enabled = active && webView?.canGoBack() == true) {
        webView?.goBack()
    }

    Box(Modifier.fillMaxSize().gridPaper()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    setBackgroundColor(android.graphics.Color.parseColor("#F6E4FB"))
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        databaseEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        // zoom do jeitinho que o site pede, sem os botõezinhos do Android
                        setSupportZoom(true)
                        builtInZoomControls = true
                        displayZoomControls = false
                        // sem viewport larga nem zoom inicial: a página tem
                        // meta viewport própria e os painéis dela são
                        // dimensionados pra largura exata da tela; com
                        // overview o WebView abria ampliado e cortava as
                        // bordas dos painéis
                        useWideViewPort = false
                        loadWithOverviewMode = false
                        textZoom = 100
                        cacheMode = WebSettings.LOAD_DEFAULT
                        // a cópia local mora nos assets do app
                        allowFileAccess = true
                        allowContentAccess = true
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest
                        ): Boolean {
                            val url = request.url
                            // arquivo local fica; link pra fora abre no navegador
                            return if (url.scheme == "file" || url.scheme == "data" ||
                                url.scheme == "blob" || url.scheme == "about"
                            ) {
                                false
                            } else {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, url))
                                }
                                true
                            }
                        }

                        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                            loading = true
                            failed = false
                        }

                        override fun onPageFinished(view: WebView, url: String) {
                            loading = false
                        }

                        override fun onReceivedError(
                            view: WebView,
                            request: WebResourceRequest,
                            error: WebResourceError
                        ) {
                            if (request.isForMainFrame) {
                                loading = false
                                failed = true
                            }
                        }
                    }
                    setInitialScale(100)
                    loadUrl(CASINHA_URL)
                    webView = this
                }
            }
        )

        if (loading && !failed) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(color = Rose)
                Text("abrindo a casinha... ♡", color = Muted, fontSize = 13.sp, fontFamily = PixelFont)
            }
        }

        if (failed) {
            Box(
                modifier = Modifier.fillMaxSize().gridPaper().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                SoftCard {
                    PixelText("a casinha não abriu", color = Ink, size = 20)
                    Text(
                        "ela tropeçou ao abrir. tenta de novo, tá?",
                        color = Muted, fontSize = 12.sp
                    )
                    CushionButton(
                        text = "tentar de novo ♡",
                        onClick = {
                            failed = false
                            loading = true
                            webView?.loadUrl(CASINHA_URL)
                        }
                    )
                }
            }
        }
    }
}
