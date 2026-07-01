package com.bancarpro.app;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import androidx.core.app.ActivityCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.util.Set;
import java.util.UUID;

/**
 * Puente JS <-> Android nativo para impresión.
 *
 * Métodos expuestos a JavaScript (namespace: window.AndroidPrinter):
 *   - printPdfA4(String html, String jobName): imprime PDF/A4 usando PrintManager
 *   - listPairedBluetooth(): retorna JSON con impresoras Bluetooth emparejadas
 *   - printThermal(String text, int widthMm, String macAddress): imprime en térmica BT (ESC/POS)
 *   - hasBluetooth(): retorna true si el dispositivo tiene Bluetooth
 *   - hasPrintService(): retorna true si el servicio de impresión Android está disponible
 */
public class PrinterBridge {

    private static final String TAG = "PrinterBridge";
    // UUID estándar SPP (Serial Port Profile) para impresoras Bluetooth
    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private final Activity activity;
    private final WebView webView;

    public PrinterBridge(Activity activity, WebView webView) {
        this.activity = activity;
        this.webView = webView;
    }

    // ═══════════════════════════════════════════════════════════════
    //  PDF / A4  (para tickets grandes y reportes contables)
    // ═══════════════════════════════════════════════════════════════
    @JavascriptInterface
    public boolean hasPrintService() {
        try {
            return activity.getSystemService(android.content.Context.PRINT_SERVICE) != null;
        } catch (Exception e) {
            return false;
        }
    }

    @JavascriptInterface
    public void printPdfA4(final String html, final String jobName) {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                try {
                    // WebView temporal para renderizar y generar el PDF
                    final WebView printWv = new WebView(activity);
                    printWv.getSettings().setJavaScriptEnabled(false);
                    printWv.getSettings().setDefaultTextEncodingName("utf-8");
                    printWv.setWebViewClient(new android.webkit.WebViewClient() {
                        @Override
                        public void onPageFinished(WebView view, String url) {
                            try {
                                PrintManager pm = (PrintManager) activity.getSystemService(android.content.Context.PRINT_SERVICE);
                                if (pm == null) {
                                    notifyJs("onPrintError", "PrintManager no disponible");
                                    return;
                                }
                                String jname = (jobName == null || jobName.isEmpty()) ? "MiBancaPOS" : jobName;
                                android.print.PrintDocumentAdapter adapter = view.createPrintDocumentAdapter(jname);
                                PrintAttributes.Builder ab = new PrintAttributes.Builder()
                                        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                                        .setResolution(new PrintAttributes.Resolution("pdf", "pdf", 600, 600))
                                        .setMinMargins(PrintAttributes.Margins.NO_MARGINS);
                                pm.print(jname, adapter, ab.build());
                                notifyJs("onPrintStarted", jname);
                            } catch (Exception e) {
                                Log.e(TAG, "Error PrintManager", e);
                                notifyJs("onPrintError", e.getMessage());
                            }
                        }
                    });
                    // Cargamos con base file:///android_asset/ para poder usar rutas locales si hicieran falta
                    printWv.loadDataWithBaseURL("file:///android_asset/public/",
                            wrapHtml(html), "text/HTML", "UTF-8", null);
                } catch (Exception e) {
                    Log.e(TAG, "printPdfA4 fatal", e);
                    notifyJs("onPrintError", e.getMessage());
                }
            }
        });
    }

    private String wrapHtml(String body) {
        // Estilos A4 optimizados para impresión y guardado a PDF
        return "<!DOCTYPE html><html><head><meta charset='UTF-8'>" +
                "<style>" +
                "@page{size:A4;margin:14mm}" +
                "body{font-family:Arial,Helvetica,sans-serif;color:#000;background:#fff;font-size:11pt;margin:0}" +
                ".pa-header{display:flex;justify-content:space-between;align-items:flex-start;border-bottom:2px solid #000;padding-bottom:6mm;margin-bottom:6mm}" +
                ".pa-header h1{font-size:18pt;margin:0}" +
                ".pa-header .meta{font-size:9pt;color:#444;text-align:right}" +
                "h2{font-size:13pt;margin:4mm 0 2mm}" +
                "table{width:100%;border-collapse:collapse;font-size:9pt;margin-top:2mm;page-break-inside:auto}" +
                "table th,table td{border:1px solid #888;padding:2mm 2.5mm;text-align:left;color:#000}" +
                "table th{background:#eee;font-size:8.5pt;text-transform:uppercase}" +
                "tr{page-break-inside:avoid}" +
                ".pa-totals{margin-top:5mm;display:flex;gap:8mm;flex-wrap:wrap}" +
                ".pa-totals .box{border:1px solid #444;padding:3mm 5mm;min-width:42mm}" +
                ".pa-totals .box .l{font-size:8pt;color:#555;text-transform:uppercase}" +
                ".pa-totals .box .v{font-size:14pt;font-weight:bold;margin-top:1mm}" +
                ".pt-center{text-align:center}" +
                ".pt-title{font-size:15pt;font-weight:bold}" +
                ".pt-line{border-top:1px dashed #666;margin:3mm 0}" +
                ".pt-row{display:flex;justify-content:space-between;font-family:'Courier New',monospace;font-size:11pt}" +
                "</style></head><body>" + body + "</body></html>";
    }

    // ═══════════════════════════════════════════════════════════════
    //  Bluetooth térmico  (ESC/POS 58 mm y 80 mm)
    // ═══════════════════════════════════════════════════════════════
    @JavascriptInterface
    public boolean hasBluetooth() {
        return BluetoothAdapter.getDefaultAdapter() != null;
    }

    @JavascriptInterface
    public String listPairedBluetooth() {
        JSONArray arr = new JSONArray();
        try {
            BluetoothAdapter ba = BluetoothAdapter.getDefaultAdapter();
            if (ba == null) {
                return arr.toString();
            }
            // Permiso BLUETOOTH_CONNECT en Android 12+
            if (Build.VERSION.SDK_INT >= 31) {
                if (ActivityCompat.checkSelfPermission(activity, "android.permission.BLUETOOTH_CONNECT")
                        != PackageManager.PERMISSION_GRANTED) {
                    // pedir permiso
                    ActivityCompat.requestPermissions(activity,
                            new String[]{"android.permission.BLUETOOTH_CONNECT", "android.permission.BLUETOOTH_SCAN"}, 1234);
                    // devolver vacío en este intento (el usuario tras conceder el permiso volverá a llamar)
                    JSONObject info = new JSONObject();
                    info.put("__needsPermission", true);
                    arr.put(info);
                    return arr.toString();
                }
            }
            if (!ba.isEnabled()) {
                JSONObject info = new JSONObject();
                info.put("__bluetoothOff", true);
                arr.put(info);
                return arr.toString();
            }
            Set<BluetoothDevice> devs = ba.getBondedDevices();
            for (BluetoothDevice d : devs) {
                JSONObject o = new JSONObject();
                o.put("name", safeName(d));
                o.put("address", d.getAddress());
                arr.put(o);
            }
        } catch (Exception e) {
            Log.e(TAG, "listPairedBluetooth", e);
        }
        return arr.toString();
    }

    private String safeName(BluetoothDevice d) {
        try {
            String n = d.getName();
            return n == null ? "" : n;
        } catch (SecurityException se) {
            return "";
        }
    }

    /**
     * Imprime en impresora térmica Bluetooth vía ESC/POS.
     *
     * @param text          texto plano a imprimir (líneas separadas por \n)
     * @param widthMm       58 u 80
     * @param macAddress    dirección MAC de la impresora emparejada
     */
    @JavascriptInterface
    public void printThermal(final String text, final int widthMm, final String macAddress) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                BluetoothSocket socket = null;
                OutputStream out = null;
                try {
                    BluetoothAdapter ba = BluetoothAdapter.getDefaultAdapter();
                    if (ba == null) { notifyJs("onThermalError", "El dispositivo no tiene Bluetooth"); return; }
                    if (Build.VERSION.SDK_INT >= 31) {
                        if (ActivityCompat.checkSelfPermission(activity, "android.permission.BLUETOOTH_CONNECT")
                                != PackageManager.PERMISSION_GRANTED) {
                            notifyJs("onThermalError", "Falta permiso BLUETOOTH_CONNECT");
                            return;
                        }
                    }
                    if (!ba.isEnabled()) { notifyJs("onThermalError", "Bluetooth apagado"); return; }
                    BluetoothDevice dev = ba.getRemoteDevice(macAddress);
                    socket = dev.createRfcommSocketToServiceRecord(SPP_UUID);
                    ba.cancelDiscovery();
                    socket.connect();
                    out = socket.getOutputStream();

                    // 1) Init
                    out.write(new byte[]{0x1B, 0x40}); // ESC @

                    // 2) Set char code table CP437 / Latin - queremos español => 16 (WPC1252) o 19 (PC858)
                    out.write(new byte[]{0x1B, 0x74, 19});

                    // 3) Título en doble ancho/alto para cabecera del ticket
                    //    (Ya insertamos etiquetas <BIG>...</BIG> en JS antes de enviar)
                    byte[] payload = renderEscPos(text);
                    out.write(payload);

                    // 4) Avance y corte
                    out.write(new byte[]{0x0A, 0x0A, 0x0A, 0x0A});      // avanza 4 líneas
                    out.write(new byte[]{0x1D, 0x56, 0x42, 0x00});      // corte total GS V B
                    out.flush();

                    notifyJs("onThermalOk", "Impresión enviada (" + widthMm + " mm)");
                } catch (Exception e) {
                    Log.e(TAG, "printThermal", e);
                    notifyJs("onThermalError", e.getMessage() == null ? "Error de impresión" : e.getMessage());
                } finally {
                    try { if (out != null) out.close(); } catch (Exception ignore) {}
                    try { if (socket != null) socket.close(); } catch (Exception ignore) {}
                }
            }
        }).start();
    }

    /**
     * Convierte texto plano con etiquetas de formato simple a bytes ESC/POS.
     * Etiquetas soportadas:
     *   <C>...</C>   centrar
     *   <L>...</L>   izquierda (default)
     *   <B>...</B>   negrita
     *   <BIG>...</BIG> doble ancho+alto
     *   <HR>         línea de guiones automática (32 o 48 char según ancho)
     */
    private byte[] renderEscPos(String text) {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        try {
            String t = text == null ? "" : text;
            // Reemplazar <HR>
            String hr32 = "--------------------------------\n";
            String hr48 = "------------------------------------------------\n";
            // por defecto asumimos 32 (58mm). Si el texto trae token [W80], usamos 48.
            boolean w80 = t.contains("[W80]");
            t = t.replace("[W80]", "").replace("[W58]", "");
            t = t.replace("<HR>", w80 ? hr48 : hr32);

            // parser lineal muy simple
            int i = 0;
            while (i < t.length()) {
                if (t.startsWith("<C>", i))    { bos.write(new byte[]{0x1B, 0x61, 0x01}); i += 3; continue; }
                if (t.startsWith("</C>", i))   { bos.write(new byte[]{0x1B, 0x61, 0x00}); i += 4; continue; }
                if (t.startsWith("<L>", i))    { bos.write(new byte[]{0x1B, 0x61, 0x00}); i += 3; continue; }
                if (t.startsWith("</L>", i))   { bos.write(new byte[]{0x1B, 0x61, 0x00}); i += 4; continue; }
                if (t.startsWith("<B>", i))    { bos.write(new byte[]{0x1B, 0x45, 0x01}); i += 3; continue; }
                if (t.startsWith("</B>", i))   { bos.write(new byte[]{0x1B, 0x45, 0x00}); i += 4; continue; }
                if (t.startsWith("<BIG>", i))  { bos.write(new byte[]{0x1D, 0x21, 0x11}); i += 5; continue; }
                if (t.startsWith("</BIG>", i)) { bos.write(new byte[]{0x1D, 0x21, 0x00}); i += 6; continue; }
                // char normal
                char c = t.charAt(i);
                // acentos: mapear a cp858/cp1252 aproximado
                if (c > 127) {
                    // usar Windows-1252 para tildes/eñe
                    try {
                        bos.write(String.valueOf(c).getBytes("windows-1252"));
                    } catch (Exception e) {
                        bos.write('?');
                    }
                } else {
                    bos.write(c);
                }
                i++;
            }
        } catch (Exception e) {
            Log.e(TAG, "renderEscPos", e);
        }
        return bos.toByteArray();
    }

    // ═══════════════════════════════════════════════════════════════
    //  Notificaciones hacia JS
    // ═══════════════════════════════════════════════════════════════
    private void notifyJs(final String eventName, final String msg) {
        final String safeMsg = msg == null ? "" : msg.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n");
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                try {
                    webView.evaluateJavascript(
                            "window.dispatchEvent(new CustomEvent('androidPrinter', {detail:{event:'" + eventName + "', msg:'" + safeMsg + "'}}))",
                            null);
                } catch (Exception e) { Log.e(TAG, "notifyJs", e); }
            }
        });
    }
}
