import { useRef, useState } from "react";
import { nicknameFor } from "../lib/nickname";
import { deliveryModes } from "../config/ordering";
import { pick } from "../config/i18n";

function formatDuration(totalSeconds, t) {
  const m = Math.floor(totalSeconds / 60);
  const s = totalSeconds % 60;
  return s === 0 ? `${m}${t("minutes")}` : `${m}${t("minutes")} ${s}${t("seconds")}`;
}

const rowStyle = {
  width: "100%", display: "flex", justifyContent: "space-between", alignItems: "center",
  padding: "14px 16px", background: "#f9fafb", border: "1px solid #f3f4f6", borderRadius: 14,
  marginBottom: 10, fontSize: 14, fontWeight: 800, color: "#111827", cursor: "pointer", fontFamily: "inherit",
};

export default function SettingsModal({
  onClose, t, lang, uid,
  onToggleLang, onShowInfo, onPrivacy,
  deliveryTimeOverrides, onChangeDeliveryTime,
}) {
  // Hidden: tapping the nickname card 5 times reveals this install's anonymous
  // UID (tap it to copy), used to register a device in config/admin.js.
  const [showUid, setShowUid] = useState(false);
  const [copied, setCopied] = useState(false);
  const taps = useRef({ n: 0, at: 0 });
  const onCardTap = () => {
    const now = Date.now();
    const tp = taps.current;
    tp.n = now - tp.at < 1500 ? tp.n + 1 : 1;
    tp.at = now;
    if (tp.n >= 5) setShowUid(true);
  };
  const copyUid = async () => {
    try {
      await navigator.clipboard.writeText(uid);
      setCopied(true);
    } catch { /* clipboard unavailable: the UID is still selectable on screen */ }
  };

  return (
    <div onClick={onClose} style={{ position: "fixed", inset: 0, zIndex: 140, background: "rgba(0,0,0,0.5)", display: "flex", alignItems: "flex-end", justifyContent: "center" }}>
      <div onClick={e => e.stopPropagation()} style={{ background: "#fff", borderRadius: "24px 24px 0 0", padding: "14px 20px calc(32px + env(safe-area-inset-bottom))", width: "100%", maxWidth: 540, maxHeight: "85dvh", overflowY: "auto", overscrollBehavior: "contain", animation: "slideUp .3s ease" }}>
        <div style={{ width: 38, height: 4, borderRadius: 999, background: "#e5e7eb", margin: "0 auto 16px" }} />
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 16 }}>
          <h3 style={{ margin: 0, fontSize: 18, fontWeight: 900 }}>{t("settingsTitle")}</h3>
          <button onClick={onClose} aria-label="Close" style={{ width: 36, height: 36, borderRadius: 12, border: "none", background: "#f3f4f6", color: "#374151", fontSize: 17, cursor: "pointer", display: "flex", alignItems: "center", justifyContent: "center", padding: 0 }}>✕</button>
        </div>

        <div onClick={onCardTap} style={{ display: "flex", alignItems: "center", gap: 12, background: "#f9fafb", borderRadius: 16, padding: "14px 16px", marginBottom: showUid ? 6 : 14, border: "1px solid #f3f4f6" }}>
          <div style={{ width: 40, height: 40, borderRadius: 12, background: "#fff", display: "flex", alignItems: "center", justifyContent: "center", fontSize: 20, flexShrink: 0 }}>🙂</div>
          <div style={{ minWidth: 0 }}>
            <div style={{ fontSize: 11, color: "#9ca3af", fontWeight: 700 }}>{t("myNicknameLabel")}</div>
            <div style={{ fontSize: 15, fontWeight: 900, color: "#111827" }}>{nicknameFor(uid, lang)}</div>
          </div>
        </div>
        {showUid && uid && (
          <div onClick={copyUid} style={{ fontSize: 11, color: "#6b7280", fontFamily: "monospace", wordBreak: "break-all", userSelect: "text", padding: "0 4px", marginBottom: 14, cursor: "pointer" }}>
            UID: {uid} {copied ? "✓" : ""}
          </div>
        )}

        <button onClick={onToggleLang} style={rowStyle}>
          <span>{t("settingsLanguageLabel")}</span>
          <span style={{ color: "#9ca3af", fontWeight: 800 }}>{lang === "ko" ? "한국어" : "English"} ›</span>
        </button>

        <button onClick={onShowInfo} style={rowStyle}>
          <span>{t("settingsAppInfoLabel")}</span>
          <span style={{ color: "#9ca3af" }}>›</span>
        </button>

        <button onClick={onPrivacy} style={rowStyle}>
          <span>{t("privacyTitle")}</span>
          <span style={{ color: "#9ca3af" }}>›</span>
        </button>

        <div style={{ marginTop: 18 }}>
          <div style={{ fontWeight: 800, fontSize: 14, marginBottom: 4 }}>{t("settingsDeliveryTimeTitle")}</div>
          <div style={{ fontSize: 12, color: "#9ca3af", marginBottom: 14, lineHeight: 1.5 }}>{t("settingsDeliveryTimeDesc")}</div>
          {["rabbit", "turtle"].map(key => (
            <div key={key} style={{ marginBottom: 16 }}>
              <div style={{ display: "flex", justifyContent: "space-between", fontSize: 13, fontWeight: 800, marginBottom: 6 }}>
                <span>{deliveryModes[key].emoji} {pick(deliveryModes[key].label, lang)}</span>
                <span>{formatDuration(deliveryTimeOverrides[key], t)}</span>
              </div>
              <input
                type="range"
                min={deliveryModes[key].minSeconds}
                max={deliveryModes[key].maxSeconds}
                step={deliveryModes[key].stepSeconds}
                value={deliveryTimeOverrides[key]}
                onChange={e => onChangeDeliveryTime(key, Number(e.target.value))}
                style={{ width: "100%", accentColor: "#f97316" }}
              />
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
