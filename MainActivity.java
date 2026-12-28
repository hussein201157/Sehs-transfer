package com.sehshub.transfer;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.Toast;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.util.Collections;

public class MainActivity extends Activity {
    private WebView web;
    private ValueCallback<Uri[]> chooser;
    private AlertDialog dialog;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        // الشاشة تفضل مفتوحة علشان النقل ميقفش
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        web = new WebView(this);
        web.setBackgroundColor(0xFF090D16);
        web.getSettings().setJavaScriptEnabled(true);
        setContentView(web);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) askAddress();
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (chooser != null) chooser.onReceiveValue(null);
                chooser = callback;
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*")
                        .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                startActivityForResult(i, 1);
                return true;
            }
        });

        web.setDownloadListener((url, agent, disposition, mime, length) -> {
            String name = URLUtil.guessFileName(url, disposition, mime);
            String param = Uri.parse(url).getQueryParameter("name");
            if (param != null) name = param.substring(param.lastIndexOf('/') + 1);
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            String cookie = CookieManager.getInstance().getCookie(url);
            if (cookie != null) req.addRequestHeader("Cookie", cookie);
            req.setTitle(name);
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "sehs transfer/" + name);
            ((DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(req);
            Toast.makeText(this, "بينزل في Downloads/sehs transfer", Toast.LENGTH_LONG).show();
        });

        search();
    }

    // يدور على الكمبيوتر في الشبكة
    private void search() {
        Toast.makeText(this, "بدور على الكمبيوتر…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String found = null;
            try (DatagramSocket s = new DatagramSocket()) {
                s.setBroadcast(true);
                s.setSoTimeout(1000);
                byte[] ask = "SEHS?".getBytes();
                for (int attempt = 0; attempt < 3 && found == null; attempt++) {
                    for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                        for (InterfaceAddress a : n.getInterfaceAddresses()) {
                            InetAddress b = a.getBroadcast();
                            if (b == null) continue;
                            try {
                                s.send(new DatagramPacket(ask, ask.length, b, 8766));
                            } catch (Exception ignored) {
                            }
                        }
                    }
                    try {
                        DatagramPacket p = new DatagramPacket(new byte[64], 64);
                        s.receive(p);
                        String answer = new String(p.getData(), 0, p.getLength());
                        if (answer.startsWith("SEHS "))
                            found = "http://" + p.getAddress().getHostAddress() + ":" + answer.substring(5);
                    } catch (java.net.SocketTimeoutException ignored) {
                    }
                }
            } catch (Exception ignored) {
            }
            final String url = found;
            runOnUiThread(() -> {
                if (isFinishing()) return;
                if (url != null) web.loadUrl(url);
                else askAddress();
            });
        }).start();
    }

    private void askAddress() {
        if (isFinishing() || (dialog != null && dialog.isShowing())) return;
        EditText input = new EditText(this);
        input.setHint("192.168.1.5");
        dialog = new AlertDialog.Builder(this)
                .setTitle("مش لاقي الكمبيوتر")
                .setMessage("افتح البرنامج على الكمبيوتر، أو اكتب العنوان الظاهر عليه")
                .setView(input)
                .setCancelable(false)
                .setPositiveButton("اتصال", (d, w) -> {
                    String a = input.getText().toString().trim().replaceFirst("^https?://", "").replaceAll("/.*$", "");
                    if (a.isEmpty()) {
                        search();
                        return;
                    }
                    if (!a.contains(":")) a += ":8765";
                    web.loadUrl("http://" + a);
                })
                .setNeutralButton("دور تاني", (d, w) -> search())
                .show();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request != 1 || chooser == null) return;
        Uri[] uris = null;
        if (result == RESULT_OK && data != null) {
            if (data.getClipData() != null) {
                uris = new Uri[data.getClipData().getItemCount()];
                for (int i = 0; i < uris.length; i++) uris[i] = data.getClipData().getItemAt(i).getUri();
            } else if (data.getData() != null) {
                uris = new Uri[]{data.getData()};
            }
        }
        chooser.onReceiveValue(uris);
        chooser = null;
    }
}
