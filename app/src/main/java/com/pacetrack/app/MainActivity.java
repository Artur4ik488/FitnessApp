package com.pacetrack.app;
import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.webkit.WebView;
import android.webkit.WebViewClient;
public class MainActivity extends Activity {
    private WebView web;
    private final JournalAccess journalAccess = new JournalAccess();
    private final class JournalAccess {
        private volatile boolean unlocked = false;
        private int failures = 0;
        private long blockedUntil = 0;
        private android.content.SharedPreferences prefs() { return getSharedPreferences("journal_access", MODE_PRIVATE); }
        private byte[] derive(String pin, byte[] salt) throws java.security.GeneralSecurityException {
            javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(pin.toCharArray(), salt, 120000, 256);
            try { return javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(); }
            finally { spec.clearPassword(); }
        }
        @android.webkit.JavascriptInterface public boolean hasPin() { return prefs().contains("hash"); }
        @android.webkit.JavascriptInterface public synchronized boolean setPin(String pin) {
            if (hasPin() || pin == null || !pin.matches("[0-9]{4,8}")) return false;
            try {
                byte[] salt = new byte[16]; new java.security.SecureRandom().nextBytes(salt);
                byte[] hash = derive(pin, salt);
                unlocked = prefs().edit().putString("salt", android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP)).putString("hash", android.util.Base64.encodeToString(hash, android.util.Base64.NO_WRAP)).commit();
                return unlocked;
            } catch (Exception e) { return false; }
        }
        @android.webkit.JavascriptInterface public synchronized boolean unlock(String pin) {
            if (!hasPin() || pin == null || !pin.matches("[0-9]{4,8}") || android.os.SystemClock.elapsedRealtime() < blockedUntil) return false;
            try {
                byte[] salt = android.util.Base64.decode(prefs().getString("salt", ""), android.util.Base64.NO_WRAP);
                byte[] hash = android.util.Base64.decode(prefs().getString("hash", ""), android.util.Base64.NO_WRAP);
                unlocked = java.security.MessageDigest.isEqual(hash, derive(pin, salt));
                if (unlocked) failures = 0;
                else if (++failures >= 5) { blockedUntil = android.os.SystemClock.elapsedRealtime() + 30000; failures = 0; }
                return unlocked;
            } catch (Exception e) { unlocked = false; return false; }
        }
        @android.webkit.JavascriptInterface public boolean isUnlocked() { return unlocked; }
        @android.webkit.JavascriptInterface public void lock() { unlocked = false; }
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(16,23,25));
        getWindow().setNavigationBarColor(Color.rgb(16,23,25));
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(16,23,25));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccessFromFileURLs(false);
        web.getSettings().setAllowUniversalAccessFromFileURLs(false);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setBlockNetworkLoads(false);
        web.getSettings().setUserAgentString(web.getSettings().getUserAgentString()+" PaceTrack/1.2 (https://github.com/Artur4ik488/FitnessApp)");
        web.addJavascriptInterface(journalAccess, "JournalAccess");
        web.setWebChromeClient(new android.webkit.WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override public android.webkit.WebResourceResponse shouldInterceptRequest(WebView v, android.webkit.WebResourceRequest r) {
                android.net.Uri u=r.getUrl(); String s=u.getScheme();
                if (("https".equals(s) && "tile.openstreetmap.org".equals(u.getHost())) || "file".equals(s) || "data".equals(s)) return null;
                return new android.webkit.WebResourceResponse("text/plain", "UTF-8", new java.io.ByteArrayInputStream(new byte[0]));
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, android.webkit.WebResourceRequest r) { return true; }
        });
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }
    @Override protected void onPause() {
        journalAccess.lock();
        if (web != null) web.evaluateJavascript("window.lockJournal && window.lockJournal()", null);
        super.onPause();
    }
    @Override public void onBackPressed() { web.evaluateJavascript("window.goBack && window.goBack()",null); }
    @Override protected void onDestroy() { if(web != null) { web.destroy(); } super.onDestroy(); }
}
