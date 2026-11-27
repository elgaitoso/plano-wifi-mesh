package ar.planowifi.mesh;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.Uri;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Plano WiFi: el planificador corre en un WebView (assets/index.html) y esta actividad le da
 * lo que un navegador no puede: la señal WiFi real del celular (red conectada y escaneo de redes).
 */
@SuppressWarnings("deprecation")
public class MainActivity extends Activity {

    private static final int REQ_PERM = 11;
    private static final int REQ_FILE = 12;
    private static final String PERM_NEARBY = "android.permission.NEARBY_WIFI_DEVICES";

    private WebView web;
    private WifiManager wifi;
    private ValueCallback<Uri[]> fileCallback;
    private boolean receiverOn = false;

    private final BroadcastReceiver scanReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            callJs("window.onNativeScan&&window.onNativeScan()");
        }
    };

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        wifi = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);

        web = new WebView(this);
        web.setBackgroundColor(0xFF0C1526);
        web.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setTextZoom(100);
        s.setSupportZoom(false);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                String scheme = u.getScheme();
                if ("http".equals(scheme) || "https".equals(scheme)) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, u));
                    } catch (Exception ignored) {
                    }
                    return true;
                }
                return false;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (fileCallback != null) {
                    fileCallback.onReceiveValue(null);
                }
                fileCallback = callback;
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                pick.addCategory(Intent.CATEGORY_OPENABLE);
                pick.setType("image/*");
                try {
                    startActivityForResult(Intent.createChooser(pick, "Elegir foto del plano"), REQ_FILE);
                } catch (Exception e) {
                    fileCallback.onReceiveValue(null);
                    fileCallback = null;
                }
                return true;
            }
        });

        web.addJavascriptInterface(new Bridge(), "WifiBridge");
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        if (!receiverOn) {
            IntentFilter filter = new IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(scanReceiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(scanReceiver, filter);
            }
            receiverOn = true;
        }
    }

    @Override
    protected void onPause() {
        if (receiverOn) {
            try {
                unregisterReceiver(scanReceiver);
            } catch (Exception ignored) {
            }
            receiverOn = false;
        }
        web.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.destroy();
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("(window.onNativeBack&&window.onNativeBack())?1:0", new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                if (!"1".equals(value)) {
                    moveTaskToBack(true);
                }
            }
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE && fileCallback != null) {
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                result = new Uri[]{data.getData()};
            }
            fileCallback.onReceiveValue(result);
            fileCallback = null;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERM) {
            callJs("window.onNativePerm&&window.onNativePerm()");
        }
    }

    private void callJs(final String js) {
        if (web == null) {
            return;
        }
        web.post(new Runnable() {
            @Override
            public void run() {
                web.evaluateJavascript(js, null);
            }
        });
    }

    private boolean hasPermission() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(PERM_NEARBY) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return true;
    }

    private boolean locationOn() {
        try {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) {
                return false;
            }
            if (Build.VERSION.SDK_INT >= 28) {
                return lm.isLocationEnabled();
            }
            return lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (Exception e) {
            return false;
        }
    }

    /** Lo que el planificador puede pedirle al celular. Todo devuelve JSON como texto. */
    private class Bridge {

        @SuppressLint("MissingPermission")
        @JavascriptInterface
        public String getStatus() {
            JSONObject o = new JSONObject();
            try {
                o.put("perm", hasPermission());
                o.put("wifi", wifi != null && wifi.isWifiEnabled());
                o.put("loc", locationOn());
                o.put("sdk", Build.VERSION.SDK_INT);
                Object conn = JSONObject.NULL;
                if (wifi != null && wifi.isWifiEnabled()) {
                    WifiInfo wi = wifi.getConnectionInfo();
                    if (wi != null && wi.getRssi() > -127 && wi.getRssi() < 0) {
                        JSONObject c = new JSONObject();
                        String ssid = wi.getSSID();
                        if (ssid == null || ssid.contains("unknown ssid")) {
                            ssid = "";
                        } else if (ssid.length() >= 2 && ssid.startsWith("\"") && ssid.endsWith("\"")) {
                            ssid = ssid.substring(1, ssid.length() - 1);
                        }
                        String bssid = wi.getBSSID();
                        c.put("ssid", ssid);
                        c.put("bssid", bssid == null ? "" : bssid.toLowerCase(Locale.US));
                        c.put("rssi", wi.getRssi());
                        c.put("freq", wi.getFrequency());
                        c.put("link", wi.getLinkSpeed());
                        conn = c;
                    }
                }
                o.put("conn", conn);
            } catch (Exception ignored) {
            }
            return o.toString();
        }

        @SuppressLint("MissingPermission")
        @JavascriptInterface
        public String getScan() {
            JSONArray a = new JSONArray();
            try {
                if (wifi == null || !hasPermission()) {
                    return "[]";
                }
                List<ScanResult> results = wifi.getScanResults();
                if (results == null) {
                    return "[]";
                }
                long now = SystemClock.elapsedRealtime();
                for (ScanResult r : results) {
                    if (r == null || r.BSSID == null) {
                        continue;
                    }
                    JSONObject o = new JSONObject();
                    o.put("b", r.BSSID.toLowerCase(Locale.US));
                    o.put("s", r.SSID == null ? "" : r.SSID);
                    o.put("l", r.level);
                    o.put("f", r.frequency);
                    o.put("a", Math.max(0L, now - r.timestamp / 1000L));
                    a.put(o);
                }
            } catch (Exception ignored) {
            }
            return a.toString();
        }

        /** Pide un escaneo nuevo. Devuelve false si Android lo está limitando (4 cada 2 minutos). */
        @SuppressLint("MissingPermission")
        @JavascriptInterface
        public boolean scan() {
            try {
                return wifi != null && hasPermission() && wifi.startScan();
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public void requestPermissions() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    boolean askedBefore = shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION);
                    List<String> p = new ArrayList<String>();
                    p.add(Manifest.permission.ACCESS_FINE_LOCATION);
                    p.add(Manifest.permission.ACCESS_COARSE_LOCATION);
                    if (Build.VERSION.SDK_INT >= 33) {
                        p.add(PERM_NEARBY);
                    }
                    MainActivity.this.requestPermissions(p.toArray(new String[0]), REQ_PERM);
                    // Si el permiso ya fue rechazado dos veces Android no vuelve a preguntar: se abre la ficha de la app
                    if (!askedBefore && getPreferences(MODE_PRIVATE).getBoolean("asked", false) && !hasPermission()) {
                        openAppSettings();
                    }
                    getPreferences(MODE_PRIVATE).edit().putBoolean("asked", true).apply();
                }
            });
        }

        @JavascriptInterface
        public void openSettings(final String kind) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        if ("loc".equals(kind)) {
                            startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                        } else if ("wifi".equals(kind)) {
                            startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
                        } else if ("dev".equals(kind)) {
                            startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
                        } else {
                            openAppSettings();
                        }
                    } catch (Exception e) {
                        try {
                            startActivity(new Intent(Settings.ACTION_SETTINGS));
                        } catch (Exception ignored) {
                        }
                    }
                }
            });
        }

        @JavascriptInterface
        public void copy(final String text) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText("Plano WiFi", text));
                        }
                    } catch (Exception ignored) {
                    }
                }
            });
        }
    }

    private void openAppSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(Uri.fromParts("package", getPackageName(), null));
            startActivity(i);
        } catch (Exception ignored) {
        }
    }
}
