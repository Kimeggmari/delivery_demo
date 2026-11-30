package com.eggmari.foodneverarrives;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.getcapacitor.PluginCall;

import io.adrop.ads.banner.AdropBanner;
import io.adrop.ads.banner.AdropBannerListener;
import io.adrop.ads.model.AdropErrorCode;
import io.adrop.ads.nativeAd.AdropMediaView;
import io.adrop.ads.nativeAd.AdropNativeAd;
import io.adrop.ads.nativeAd.AdropNativeAdListener;
import io.adrop.ads.nativeAd.AdropNativeAdView;

/**
 * One inline Adrop ad (banner or native) laid over the Capacitor WebView.
 * Android counterpart of InlineAdSlot in ios/App/App/AdropPlugin.swift.
 *
 * The web placeholder reports its document-space rect (CSS px). The ad lives in
 * a clip view that sits on top of the WebView, covering the band between the
 * page's sticky header and fixed bottom bar. The ad is shifted by the WebView's
 * scroll offset, so it scrolls with the page and is clipped at the band edges.
 */
final class InlineAdSlot {
    private static final String TAG = "AdropInline";

    interface EventSink {
        void onEvent(String type, String error);
    }

    /** Document-space placement reported by the web placeholder (CSS px). */
    static final class Layout {
        float x, y, width, height, clipTop, clipBottom;
        boolean visible;

        static Layout from(PluginCall call) {
            Layout l = new Layout();
            l.x = num(call, "x");
            l.y = num(call, "y");
            l.width = num(call, "width");
            l.height = num(call, "height");
            l.clipTop = num(call, "clipTop");
            l.clipBottom = num(call, "clipBottom");
            Boolean v = call.getBoolean("visible", false);
            l.visible = v != null && v;
            return l;
        }

        private static float num(PluginCall call, String key) {
            Double d = call.getDouble(key);
            return d == null ? 0f : d.floatValue();
        }
    }

    final ClipView clipView;
    Layout layout = new Layout();

    private final float density;
    private final View adView;
    private AdropBanner banner;
    private AdropNativeAd nativeAd;
    private NativeAdCard nativeCard;

    InlineAdSlot(Activity activity, WebView webView, String unitId, String type, EventSink sink) {
        density = activity.getResources().getDisplayMetrics().density;
        clipView = new ClipView(activity, webView);
        clipView.setClipChildren(true);
        clipView.setVisibility(View.INVISIBLE);

        if ("native".equals(type)) {
            NativeAdCard card = new NativeAdCard(activity);
            AdropNativeAd ad = new AdropNativeAd(activity, unitId, null);
            ad.setListener(new AdropNativeAdListener() {
                @Override
                public void onAdReceived(AdropNativeAd received) {
                    card.bind(received);
                    sink.onEvent("received", null);
                }

                @Override
                public void onAdClicked(AdropNativeAd clicked) {}

                @Override
                public void onAdFailedToReceive(AdropNativeAd failed, AdropErrorCode code) {
                    Log.w(TAG, "native " + unitId + " failed: " + code);
                    sink.onEvent("failed", String.valueOf(code));
                }
            });
            nativeAd = ad;
            nativeCard = card;
            adView = card;
        } else {
            AdropBanner b = new AdropBanner(activity, unitId, null);
            b.setListener(new AdropBannerListener() {
                @Override
                public void onAdReceived(AdropBanner received) {
                    Log.i(TAG, "banner " + unitId + " received, backfilled=" + received.isBackfilled());
                    sink.onEvent("received", null);
                }

                @Override
                public void onAdClicked(AdropBanner clicked) {}

                @Override
                public void onAdFailedToReceive(AdropBanner failed, AdropErrorCode code) {
                    Log.w(TAG, "banner " + unitId + " failed: " + code);
                    sink.onEvent("failed", String.valueOf(code));
                }
            });
            banner = b;
            adView = b;
        }
        clipView.addView(adView, new FrameLayout.LayoutParams(1, 1));
    }

    void load() {
        if (banner != null) banner.load();
        if (nativeAd != null) nativeAd.load();
    }

    /** Lines the clip band and the ad up with the WebView's current frame and scroll. */
    void reposition(WebView webView) {
        int top = Math.round(layout.clipTop * density);
        int band = Math.max(0, webView.getHeight() - top - Math.round(layout.clipBottom * density));
        resize(clipView, webView.getWidth(), band);
        clipView.setX(webView.getX());
        clipView.setY(webView.getY() + top);

        int w = Math.round(layout.width * density);
        int h = Math.round(layout.height * density);
        resize(adView, Math.max(1, w), Math.max(1, h));
        adView.setTranslationX(Math.round(layout.x * density) - webView.getScrollX());
        adView.setTranslationY(Math.round(layout.y * density) - webView.getScrollY() - top);

        boolean show = layout.visible && w > 0 && h > 0 && band > 0;
        clipView.setVisibility(show ? View.VISIBLE : View.INVISIBLE);
    }

    void destroy() {
        if (banner != null) banner.destroy();
        if (nativeCard != null) nativeCard.destroy();
        if (nativeAd != null) nativeAd.destroy();
        ViewGroup parent = (ViewGroup) clipView.getParent();
        if (parent != null) parent.removeView(clipView);
    }

    private static void resize(View v, int w, int h) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp != null && lp.width == w && lp.height == h) return;
        if (lp == null) lp = new ViewGroup.LayoutParams(w, h);
        lp.width = w;
        lp.height = h;
        v.setLayoutParams(lp);
    }

    /**
     * Band container over the WebView. Taps outside the ad fall through to the
     * WebView (this view isn't clickable). A vertical drag that starts on the
     * ad is handed to the WebView, so the page still scrolls when the finger
     * lands on an ad.
     */
    static final class ClipView extends FrameLayout {
        private final WebView webView;
        private final int touchSlop;
        private float downX, downY;
        private boolean forwarding;

        ClipView(Activity activity, WebView webView) {
            super(activity);
            this.webView = webView;
            this.touchSlop = ViewConfiguration.get(activity).getScaledTouchSlop();
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = ev.getX();
                    downY = ev.getY();
                    forwarding = false;
                    return false;
                case MotionEvent.ACTION_MOVE:
                    float dx = Math.abs(ev.getX() - downX);
                    float dy = Math.abs(ev.getY() - downY);
                    if (dy > touchSlop && dy > dx) {
                        forwarding = true;
                        MotionEvent down = MotionEvent.obtain(ev.getDownTime(), ev.getEventTime(),
                                MotionEvent.ACTION_DOWN, downX, downY, 0);
                        forward(down);
                        down.recycle();
                        return true;
                    }
                    return false;
                default:
                    return false;
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            if (!forwarding) return false;
            forward(ev);
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                forwarding = false;
            }
            return true;
        }

        private void forward(MotionEvent ev) {
            MotionEvent e = MotionEvent.obtain(ev);
            e.offsetLocation(getX() - webView.getX(), getY() - webView.getY());
            webView.onTouchEvent(e);
            e.recycle();
        }
    }

    /**
     * Native ad layout for the 320×180 unit: 16:9 media with a headline /
     * call-to-action strip underneath. The web placeholder reserves the same
     * height (width × 9/16 + STRIP_HEIGHT_DP), see AdropSlot.jsx.
     */
    static final class NativeAdCard extends FrameLayout {
        static final int STRIP_HEIGHT_DP = 52;

        private final AdropNativeAdView adView;
        private final AdropMediaView mediaView;
        private final TextView headline;
        private final TextView cta;

        NativeAdCard(Activity activity) {
            super(activity);
            float d = activity.getResources().getDisplayMetrics().density;

            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.WHITE);
            bg.setCornerRadius(16 * d);
            bg.setStroke(Math.max(1, Math.round(d)), Color.rgb(229, 231, 235));
            setBackground(bg);
            final float radius = 16 * d;
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
                }
            });
            setClipToOutline(true);

            adView = new AdropNativeAdView(activity, null);
            LinearLayout column = new LinearLayout(activity);
            column.setOrientation(LinearLayout.VERTICAL);

            mediaView = new AdropMediaView(activity, null);
            mediaView.setBackgroundColor(Color.rgb(243, 244, 246));
            column.addView(mediaView, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            LinearLayout strip = new LinearLayout(activity);
            strip.setOrientation(LinearLayout.HORIZONTAL);
            strip.setGravity(Gravity.CENTER_VERTICAL);
            strip.setPadding(Math.round(14 * d), 0, Math.round(12 * d), 0);

            headline = new TextView(activity);
            headline.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            headline.setTypeface(Typeface.DEFAULT_BOLD);
            headline.setTextColor(Color.rgb(17, 24, 39));
            headline.setSingleLine(true);
            headline.setEllipsize(TextUtils.TruncateAt.END);
            strip.addView(headline, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            cta = new TextView(activity);
            cta.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            cta.setTypeface(Typeface.DEFAULT_BOLD);
            cta.setTextColor(Color.WHITE);
            cta.setSingleLine(true);
            cta.setEllipsize(TextUtils.TruncateAt.END);
            cta.setGravity(Gravity.CENTER);
            cta.setPadding(Math.round(12 * d), 0, Math.round(12 * d), 0);
            GradientDrawable ctaBg = new GradientDrawable();
            ctaBg.setColor(Color.rgb(234, 88, 12));
            ctaBg.setCornerRadius(10 * d);
            cta.setBackground(ctaBg);
            LinearLayout.LayoutParams ctaLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(32 * d));
            ctaLp.leftMargin = Math.round(10 * d);
            strip.addView(cta, ctaLp);

            column.addView(strip, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.round(STRIP_HEIGHT_DP * d)));

            adView.addView(column, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            addView(adView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        void bind(AdropNativeAd ad) {
            // The SDK renders the media and tracks clicks/impressions on bound
            // views, but text comes from the ad object.
            String title = ad.getHeadline();
            headline.setText(TextUtils.isEmpty(title) ? ad.getBody() : title);
            String action = ad.getCallToAction();
            cta.setText(action);
            cta.setVisibility(TextUtils.isEmpty(action) ? View.GONE : View.VISIBLE);
            adView.setMediaView(mediaView);
            adView.setHeadLineView(headline, null);
            adView.setCallToActionView(cta);
            adView.setEntireClick(true);
            adView.setNativeAd(ad);
        }

        void destroy() {
            adView.destroy();
        }
    }
}
