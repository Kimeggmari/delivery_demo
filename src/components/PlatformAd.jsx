import { Capacitor } from "@capacitor/core";
import AdSlot from "./AdSlot";
import AdropSlot from "./AdropSlot";
import { ADROP_UNITS } from "../lib/adrop";
import { unitIdFor } from "../config/adUnits";

// One ad placement, whichever SDK the platform uses:
// - iOS / Android app: native Adrop view laid over the WebView (AdropSlot).
//   iOS units live in lib/adrop.js, Android units in config/adUnits.js.
// - Web / dev preview: Adrop web SDK inside the page (AdSlot). Not used in the
//   Android app: its WebView is https://localhost, which Adrop only serves test ads.
// Both only draw their frame (`style`, `label`) once an ad is actually shown.
const IOS_UNIT = {
  homeBanner: ADROP_UNITS.homeBanner,
  trackingBanner: ADROP_UNITS.trackingBanner,
  completeNative: ADROP_UNITS.completeNative,
};

export default function PlatformAd({ slot, type = "banner", width, height, hidden, label, style }) {
  if (Capacitor.getPlatform() === "ios") {
    return <AdropSlot unitId={IOS_UNIT[slot]} type={type} width={width} height={height} hidden={hidden} label={label} style={style} />;
  }
  if (Capacitor.getPlatform() === "android" && Capacitor.isNativePlatform()) {
    return <AdropSlot unitId={unitIdFor(slot, "android")} type={type} width={width} height={height} hidden={hidden} label={label} style={style} />;
  }
  return <AdSlot slot={slot} label={label} frameStyle={style} />;
}
