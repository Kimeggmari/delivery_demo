import { Capacitor, registerPlugin } from "@capacitor/core";

// Android native Adrop bridge (AdropNativePlugin.java): the bottom popup and
// inline banner/native views laid over the WebView (used via lib/adrop.js).
export const AdropNative = registerPlugin("AdropNative");

let popupRequested = false;

// Shows the native bottom popup at most once per app launch.
// Rejections (no fill, "hide for today", SDK not configured) are expected and ignored.
export async function showNativePopupOnce(unitId) {
  if (popupRequested || !Capacitor.isNativePlatform() || !unitId) return;
  popupRequested = true;
  try {
    await AdropNative.showPopup({ unitId });
  } catch (err) {
    console.info("Adrop popup not shown:", err?.message || err);
  }
}
