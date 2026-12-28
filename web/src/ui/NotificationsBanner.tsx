import { useEffect, useState } from "react";
import { collection, getDocs, limit, orderBy, query } from "firebase/firestore";
import { getFirebaseDb } from "@/net/firebase";
import { getAppConfig } from "@/net/remoteConfig";
import { usePrefs } from "@/state/prefs";

interface InAppNotice {
  id: string;
  title: string;
  body: string;
}

export function NotificationsBanner() {
  const lang = usePrefs((s) => s.lang);
  const isAr = lang === "ar";
  const [bannerText, setBannerText] = useState("");
  const [dismissedBanner, setDismissedBanner] = useState(false);
  const [notice, setNotice] = useState<InAppNotice | null>(null);
  const [dismissedNoticeId, setDismissedNoticeId] = useState<string | null>(() => {
    try {
      return localStorage.getItem("akkrah.dismissedNotice");
    } catch {
      return null;
    }
  });

  useEffect(() => {
    void getAppConfig().then((cfg) => {
      if (cfg.announcementActive && cfg.announcementText) {
        setBannerText(cfg.announcementText);
      }
    });

    const db = getFirebaseDb();
    if (!db) return;
    const q = query(collection(db, "notifications"), orderBy("createdAt", "desc"), limit(1));
    void getDocs(q)
      .then((snap) => {
        const doc = snap.docs[0];
        if (!doc) return;
        const d = doc.data() as { title?: string; body?: string; active?: boolean };
        if (d.active === false) return;
        if (d.title || d.body) {
          setNotice({ id: doc.id, title: d.title ?? "", body: d.body ?? "" });
        }
      })
      .catch(() => {
        // Firestore may not be provisioned yet; ignore silently
      });
  }, []);

  const showBanner = Boolean(bannerText && !dismissedBanner);
  const showNotice = Boolean(notice && notice.id !== dismissedNoticeId);

  if (!showBanner && !showNotice) return null;

  return (
    <div
      role="region"
      aria-label={isAr ? "تنبيهات عكره TV" : "Akkrah TV Notifications"}
      style={{
        position: "fixed",
        bottom: "1.25rem",
        insetInlineEnd: "1.25rem",
        zIndex: 40,
        maxWidth: "420px",
        display: "flex",
        flexDirection: "column",
        gap: "0.75rem",
      }}
    >
      {showBanner && (
        <div
          style={{
            background: "rgba(13, 22, 40, 0.96)",
            border: "1px solid #38bdf8",
            borderRadius: "14px",
            padding: "0.9rem 1.1rem",
            color: "#ffffff",
            boxShadow: "0 16px 36px rgba(0,0,0,0.55)",
            display: "flex",
            alignItems: "center",
            justifyContent: "space-between",
            gap: "0.75rem",
          }}
        >
          <span style={{ fontSize: "0.95rem", lineHeight: 1.5 }}>{bannerText}</span>
          <button
            type="button"
            className="btn sm"
            onClick={() => setDismissedBanner(true)}
            style={{ flexShrink: 0 }}
          >
            {isAr ? "إغلاق" : "Close"}
          </button>
        </div>
      )}

      {showNotice && notice && (
        <div
          style={{
            background: "linear-gradient(135deg, #0d1628 0%, #13203b 100%)",
            border: "1px solid rgba(56, 189, 248, 0.45)",
            borderRadius: "14px",
            padding: "1rem 1.15rem",
            color: "#ffffff",
            boxShadow: "0 16px 36px rgba(0,0,0,0.6)",
          }}
        >
          {notice.title && <div style={{ fontWeight: 700, fontSize: "1rem", marginBottom: "0.25rem", color: "#38bdf8" }}>{notice.title}</div>}
          {notice.body && <div style={{ fontSize: "0.92rem", color: "#b8c7e0", lineHeight: 1.5 }}>{notice.body}</div>}
          <div style={{ marginTop: "0.65rem", display: "flex", justifyContent: "flex-end" }}>
            <button
              type="button"
              className="btn sm primary"
              onClick={() => {
                setDismissedNoticeId(notice.id);
                try {
                  localStorage.setItem("akkrah.dismissedNotice", notice.id);
                } catch {
                  // ignore
                }
              }}
            >
              {isAr ? "حسناً" : "OK"}
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
