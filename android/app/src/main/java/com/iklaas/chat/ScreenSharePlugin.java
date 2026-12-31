package com.iklaas.chat;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Base64;
import android.util.DisplayMetrics;
import androidx.activity.result.ActivityResult;
import androidx.core.content.ContextCompat;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

/** Real screen share: captures the phone screen and sends JPEG frames to the web app (JS draws them to a canvas -> WebRTC). */
@CapacitorPlugin(name = "ScreenShare")
public class ScreenSharePlugin extends Plugin {
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private HandlerThread thread;
    private long last = 0;
    private boolean running = false;

    @PluginMethod
    public void start(PluginCall call) {
        if (running) { call.resolve(); return; }
        MediaProjectionManager m = (MediaProjectionManager) getContext().getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        startActivityForResult(call, m.createScreenCaptureIntent(), "onConsent");
    }

    @ActivityCallback
    private void onConsent(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
            call.reject("denied");
            return;
        }
        final Intent data = result.getData();
        final int code = result.getResultCode();
        ScreenShareService.onReady = () -> new Handler(Looper.getMainLooper()).post(() -> begin(call, code, data));
        ContextCompat.startForegroundService(getContext(), new Intent(getContext(), ScreenShareService.class));
    }

    private void begin(PluginCall call, int code, Intent data) {
        try {
            MediaProjectionManager m = (MediaProjectionManager) getContext().getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            projection = m.getMediaProjection(code, data);
            thread = new HandlerThread("iklaas-screen");
            thread.start();
            final Handler h = new Handler(thread.getLooper());
            projection.registerCallback(new MediaProjection.Callback() {
                @Override
                public void onStop() {
                    cleanup();
                    notifyListeners("stopped", new JSObject());
                }
            }, h);
            DisplayMetrics dm = getContext().getResources().getDisplayMetrics();
            float sc = Math.min(1f, 720f / Math.max(dm.widthPixels, dm.heightPixels));
            final int w = Math.max(2, Math.round(dm.widthPixels * sc) / 2 * 2);
            final int hh = Math.max(2, Math.round(dm.heightPixels * sc) / 2 * 2);
            reader = ImageReader.newInstance(w, hh, PixelFormat.RGBA_8888, 2);
            reader.setOnImageAvailableListener(r -> {
                Image img = null;
                try {
                    img = r.acquireLatestImage();
                    if (img == null) return;
                    long now = System.currentTimeMillis();
                    if (now - last < 250) return;
                    last = now;
                    Image.Plane p = img.getPlanes()[0];
                    ByteBuffer buf = p.getBuffer();
                    int pad = (p.getRowStride() - p.getPixelStride() * w) / p.getPixelStride();
                    Bitmap bmp = Bitmap.createBitmap(w + pad, hh, Bitmap.Config.ARGB_8888);
                    bmp.copyPixelsFromBuffer(buf);
                    Bitmap crop = Bitmap.createBitmap(bmp, 0, 0, w, hh);
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    crop.compress(Bitmap.CompressFormat.JPEG, 55, bo);
                    JSObject o = new JSObject();
                    o.put("data", Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP));
                    o.put("w", w);
                    o.put("h", hh);
                    notifyListeners("frame", o);
                    if (crop != bmp) bmp.recycle();
                    crop.recycle();
                } catch (Exception e) {
                    // skip frame
                } finally {
                    if (img != null) img.close();
                }
            }, h);
            display = projection.createVirtualDisplay("iklaas", w, hh, dm.densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, h);
            running = true;
            call.resolve();
        } catch (Exception e) {
            cleanup();
            call.reject("start failed: " + e.getMessage());
        }
    }

    @PluginMethod
    public void stop(PluginCall call) {
        cleanup();
        call.resolve();
    }

    private void cleanup() {
        running = false;
        try { if (display != null) display.release(); } catch (Exception e) {}
        try { if (reader != null) reader.close(); } catch (Exception e) {}
        try { if (projection != null) projection.stop(); } catch (Exception e) {}
        try { if (thread != null) thread.quitSafely(); } catch (Exception e) {}
        display = null; reader = null; projection = null; thread = null;
        try { getContext().stopService(new Intent(getContext(), ScreenShareService.class)); } catch (Exception e) {}
    }
}
