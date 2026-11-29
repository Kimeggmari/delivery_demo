package com.eggmari.foodneverarrives;

import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import io.adrop.ads.model.AdropErrorCode;
import io.adrop.ads.popupAd.AdropPopupAd;
import io.adrop.ads.popupAd.AdropPopupAdListener;

import java.util.HashMap;
import java.util.Map;

// Bridges Adrop's native SDK to JS: the bottom popup, and inline banner/native
// ads laid over the WebView (InlineAdSlot). Same inline contract as the iOS
// AdropPlugin (showInline / updateInline / removeInline + "adEvent"), driven by
// src/components/AdropSlot.jsx. The Adrop web SDK can't be used here: the app
// is served from https://localhost, which Adrop always treats as a test page.
@CapacitorPlugin(name = "AdropNative")
public class AdropNativePlugin extends Plugin {
    private AdropPopupAd popup;
    private final Map<String, InlineAdSlot> slots = new HashMap<>();
    private boolean webViewHooked;

    @PluginMethod
    public void showInline(PluginCall call) {
        final String id = call.getString("id");
        final String unitId = call.getString("unitId");
        if (id == null || unitId == null || unitId.isEmpty()) {
            call.reject("id and unitId are required");
            return;
        }
        if (!FnaApplication.adropReady) {
            call.reject("Adrop is not initialized");
            return;
        }
        final String type = call.getString("type", "banner");
        final InlineAdSlot.Layout layout = InlineAdSlot.Layout.from(call);
        getActivity().runOnUiThread(() -> {
            WebView webView = bridge.getWebView();
            if (webView == null || !(webView.getParent() instanceof ViewGroup)) {
                call.reject("web view not ready");
                return;
            }
            InlineAdSlot old = slots.remove(id);
            if (old != null) old.destroy();
            InlineAdSlot slot = new InlineAdSlot(getActivity(), webView, unitId, type, (event, error) -> {
                JSObject data = new JSObject();
                data.put("id", id);
                data.put("type", event);
                if (error != null) data.put("error", error);
                notifyListeners("adEvent", data);
            });
            slot.layout = layout;
            ViewGroup parent = (ViewGroup) webView.getParent();
            parent.addView(slot.clipView, new ViewGroup.LayoutParams(0, 0));
            slots.put(id, slot);
            hookWebView(webView);
            slot.reposition(webView);
            slot.load();
            call.resolve();
        });
    }

    @PluginMethod
    public void updateInline(PluginCall call) {
        final String id = call.getString("id");
        if (id == null) {
            call.reject("id is required");
            return;
        }
        final InlineAdSlot.Layout layout = InlineAdSlot.Layout.from(call);
        getActivity().runOnUiThread(() -> {
            InlineAdSlot slot = slots.get(id);
            WebView webView = bridge.getWebView();
            if (slot != null && webView != null) {
                slot.layout = layout;
                slot.reposition(webView);
            }
            call.resolve();
        });
    }

    @PluginMethod
    public void removeInline(PluginCall call) {
        final String id = call.getString("id");
        if (id == null) {
            call.reject("id is required");
            return;
        }
        getActivity().runOnUiThread(() -> {
            InlineAdSlot slot = slots.remove(id);
            if (slot != null) slot.destroy();
            call.resolve();
        });
    }

    // Keep ads glued to the page on every native scroll / resize frame, not just
    // when JS reports a new layout.
    private void hookWebView(WebView webView) {
        if (webViewHooked) return;
        webViewHooked = true;
        webView.setOnScrollChangeListener((v, x, y, oldX, oldY) -> repositionAll(webView));
        webView.addOnLayoutChangeListener((View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) ->
                repositionAll(webView));
    }

    private void repositionAll(WebView webView) {
        for (InlineAdSlot slot : slots.values()) slot.reposition(webView);
    }

    @PluginMethod
    public void showPopup(PluginCall call) {
        final String unitId = call.getString("unitId");
        if (unitId == null || unitId.isEmpty()) {
            call.reject("unitId is required");
            return;
        }
        if (!FnaApplication.adropReady) {
            call.reject("Adrop is not initialized");
            return;
        }
        getActivity().runOnUiThread(() -> {
            destroyPopup();
            final AdropPopupAd ad = new AdropPopupAd(getActivity(), unitId);
            popup = ad;
            ad.setPopupAdListener(new AdropPopupAdListener() {
                @Override
                public void onAdReceived(AdropPopupAd received) {
                    if (getActivity() != null && !getActivity().isFinishing()) {
                        received.show(getActivity());
                    }
                    call.resolve();
                }

                @Override
                public void onAdFailedToReceive(AdropPopupAd failed, AdropErrorCode code) {
                    // e.g. no fill, or the user chose "hide for today"
                    call.reject(String.valueOf(code));
                }
            });
            ad.load();
        });
    }

    @Override
    protected void handleOnDestroy() {
        destroyPopup();
        for (InlineAdSlot slot : slots.values()) slot.destroy();
        slots.clear();
        super.handleOnDestroy();
    }

    private void destroyPopup() {
        if (popup != null) {
            popup.destroy();
            popup = null;
        }
    }
}
