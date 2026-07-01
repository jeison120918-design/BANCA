package com.bancarpro.app;

import android.os.Bundle;
import android.webkit.WebView;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    private PrinterBridge printerBridge;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        installPrinterBridge();
    }

    @Override
    protected void onStart() {
        super.onStart();
        // Si por algún motivo el bridge no se instaló en onCreate (WebView no listo),
        // lo volvemos a intentar en onStart. addJavascriptInterface es idempotente
        // (sustituye la interfaz anterior con el mismo nombre).
        installPrinterBridge();
    }

    private void installPrinterBridge() {
        try {
            if (this.bridge == null) return;
            WebView wv = this.bridge.getWebView();
            if (wv == null) return;

            // Asegurar configuración adecuada del WebView para impresión
            wv.getSettings().setJavaScriptEnabled(true);
            wv.getSettings().setDomStorageEnabled(true);
            wv.getSettings().setAllowFileAccess(true);
            wv.getSettings().setAllowContentAccess(true);

            if (printerBridge == null) {
                printerBridge = new PrinterBridge(this, wv);
            }
            // Registrar el objeto expuesto a JavaScript: window.AndroidPrinter
            wv.addJavascriptInterface(printerBridge, "AndroidPrinter");
        } catch (Exception e) {
            android.util.Log.e("MainActivity", "No se pudo inicializar PrinterBridge", e);
        }
    }
}
