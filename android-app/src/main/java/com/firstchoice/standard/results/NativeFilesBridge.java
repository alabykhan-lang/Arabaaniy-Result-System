package com.firstchoice.standard.results;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import org.json.JSONObject;
import java.io.OutputStream;

/** Saves portal-generated PDFs locally. No report data is uploaded. */
final class NativeFilesBridge {
    private static final int SAVE_PDF = 1002;
    private final Activity activity;
    private final WebView webView;
    private volatile boolean busy;
    private byte[] pendingPdf;
    private String pendingName;
    private Uri lastSaved;

    NativeFilesBridge(Activity activity, WebView webView) {
        this.activity = activity;
        this.webView = webView;
    }

    private boolean trustedPage() {
        Uri url = Uri.parse(webView.getUrl() == null ? "" : webView.getUrl());
        return "https".equals(url.getScheme()) && "arabaaniy-result-system.vercel.app".equals(url.getHost());
    }

    @JavascriptInterface
    public void saveBase64(String base64, String filename, String mime) {
        activity.runOnUiThread(() -> {
            if (!trustedPage()) return;
            if (busy) { failed("A PDF is already being saved."); return; }
            busy = true;
            new Thread(() -> {
                try {
                    if (!"application/pdf".equals(mime) || base64 == null || base64.length() > 90000000) throw new Exception();
                    byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                    if (bytes.length < 5 || bytes[0] != '%' || bytes[1] != 'P' || bytes[2] != 'D' || bytes[3] != 'F' || bytes[4] != '-') throw new Exception();
                    String name = (filename == null ? "Report Card.pdf" : filename).replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").trim();
                    if (name.isEmpty()) name = "Report Card.pdf";
                    if (!name.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")) name += ".pdf";
                    if (Build.VERSION.SDK_INT >= 29) {
                        saveToDownloads(bytes, name);
                    } else {
                        final String selectedName = name;
                        activity.runOnUiThread(() -> {
                            pendingPdf = bytes;
                            pendingName = selectedName;
                            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                            intent.addCategory(Intent.CATEGORY_OPENABLE);
                            intent.setType("application/pdf");
                            intent.putExtra(Intent.EXTRA_TITLE, selectedName);
                            try { activity.startActivityForResult(intent, SAVE_PDF); }
                            catch (Exception e) { pendingPdf = null; busy = false; failed("Could not open the save folder."); }
                        });
                    }
                } catch (Exception e) {
                    busy = false;
                    failed("The PDF could not be saved. Try again.");
                }
            }, "save-report-pdf").start();
        });
    }

    private void saveToDownloads(byte[] bytes, String name) throws Exception {
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri = activity.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new Exception();
        try {
            write(uri, bytes);
            values.clear();
            values.put(MediaStore.MediaColumns.IS_PENDING, 0);
            if (activity.getContentResolver().update(uri, values, null, null) != 1) throw new Exception();
            saved(uri, name);
        } catch (Exception e) {
            activity.getContentResolver().delete(uri, null, null);
            throw e;
        }
    }

    private void write(Uri uri, byte[] bytes) throws Exception {
        try (OutputStream out = activity.getContentResolver().openOutputStream(uri, "w")) {
            if (out == null) throw new Exception();
            out.write(bytes);
        }
    }

    boolean onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != SAVE_PDF) return false;
        byte[] bytes = pendingPdf;
        String name = pendingName;
        pendingPdf = null;
        pendingName = null;
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null || bytes == null) {
            busy = false;
            failed("PDF save cancelled.");
            return true;
        }
        Uri uri = data.getData();
        new Thread(() -> {
            try { write(uri, bytes); saved(uri, name); }
            catch (Exception e) { busy = false; failed("The PDF could not be saved."); }
        }, "save-report-pdf").start();
        return true;
    }

    private void saved(Uri uri, String name) {
        activity.runOnUiThread(() -> {
            lastSaved = uri;
            busy = false;
            if (trustedPage()) webView.evaluateJavascript("window.scanFileSaved&&window.scanFileSaved(" + JSONObject.quote(name) + ");", null);
        });
    }

    private void failed(String message) {
        activity.runOnUiThread(() -> {
            if (trustedPage()) webView.evaluateJavascript("window.scanFileFailed&&window.scanFileFailed(" + JSONObject.quote(message) + ");", null);
        });
    }

    @JavascriptInterface
    public void openSaved(String ignored) {
        activity.runOnUiThread(() -> {
            if (!trustedPage() || lastSaved == null) return;
            Intent intent = new Intent(Intent.ACTION_VIEW).setDataAndType(lastSaved, "application/pdf");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try { activity.startActivity(intent); }
            catch (Exception e) { failed("Open the PDF from your Downloads folder."); }
        });
    }

    @JavascriptInterface
    public void openDownloads() {
        activity.runOnUiThread(() -> {
            if (!trustedPage()) return;
            try { activity.startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)); }
            catch (Exception e) { failed("Open Downloads in your phone Files app."); }
        });
    }
}
