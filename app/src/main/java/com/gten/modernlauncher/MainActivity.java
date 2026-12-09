package com.gten.modernlauncher;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.util.List;

public class MainActivity extends Activity {

    private WebView webView;
    private BroadcastReceiver screenOnReceiver;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // خلفية داكنة فورية لمنع أي وميض أبيض عند التشغيل
        getWindow().getDecorView().setBackgroundColor(Color.parseColor("#06080d"));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#06080d"));
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);

        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setCacheMode(WebSettings.LOAD_NO_CACHE);
        ws.setAllowFileAccess(true);

        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                webView.evaluateJavascript("if(window.onTvWakeUp) window.onTvWakeUp();", null);
            }
        });

        setContentView(webView);
        webView.loadUrl("file:///android_asset/index.html");

        // استشعار فتح التلفاز بعد إغلاقه لإظهار عبارة الترحيب أعلى اليمين
        screenOnReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                    webView.post(() ->
                        webView.evaluateJavascript("if(window.onTvWakeUp) window.onTvWakeUp();", null)
                    );
                }
            }
        };

        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenOnReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(screenOnReceiver, filter);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (screenOnReceiver != null) {
            unregisterReceiver(screenOnReceiver);
        }
    }

    // تمرير أزرار الريموت للواجهة بسلاسة (مع ترك أزرار الصوت والباور للنظام)
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            String key = null;
            switch (event.getKeyCode()) {
                case KeyEvent.KEYCODE_DPAD_RIGHT: key = "ArrowRight"; break;
                case KeyEvent.KEYCODE_DPAD_LEFT:  key = "ArrowLeft";  break;
                case KeyEvent.KEYCODE_DPAD_UP:    key = "ArrowUp";    break;
                case KeyEvent.KEYCODE_DPAD_DOWN:  key = "ArrowDown";  break;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:      key = "Enter";      break;
                case KeyEvent.KEYCODE_BACK:       key = "Back";       break;
            }
            if (key != null) {
                final String finalKey = key;
                webView.evaluateJavascript("if(window.handleRemoteKey) window.handleRemoteKey('" + finalKey + "');", null);
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    public class AndroidBridge {
        @JavascriptInterface
        public String launchAny(String packagesCsv, String appTitle) {
            PackageManager pm = getPackageManager();
            String[] pkgs = packagesCsv.split(",");
            for (String pkg : pkgs) {
                Intent intent = pm.getLaunchIntentForPackage(pkg.trim());
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(intent);
                    return "تم فتح " + appTitle;
                }
            }
            return appTitle + " غير مثبت على الشاشة حالياً";
        }

        @JavascriptInterface
        public void openSettings() {
            startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }

        @JavascriptInterface
        public void openWifi() {
            startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }

        @JavascriptInterface
        public int getRamPercent() {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            if (mi.totalMem <= 0) return 50;
            return (int) (100 - ((mi.availMem * 100) / mi.totalMem));
        }

        @JavascriptInterface
        public int boostRam() {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            PackageManager pm = getPackageManager();
            List<ApplicationInfo> apps = pm.getInstalledApplications(0);
            String myPkg = getPackageName();
            for (ApplicationInfo info : apps) {
                if ((info.flags & ApplicationInfo.FLAG_SYSTEM) == 0 && !info.packageName.equals(myPkg)) {
                    try { am.killBackgroundProcesses(info.packageName); } catch (Exception ignored) {}
                }
            }
            return getRamPercent();
        }
    }
}