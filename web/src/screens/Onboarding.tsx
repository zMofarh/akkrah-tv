import { useEffect, useState, type FormEvent } from "react";
import { useNavigate } from "react-router-dom";
import { emptySource, saveSource } from "@/db/sources";
import type { Source } from "@/db/types";
import { useT, type TFn } from "@/i18n";
import { getAppConfig, type AkkrahAppConfig } from "@/net/remoteConfig";
import { HttpError, isElectron } from "@/net/transport";
import { usePrefs } from "@/state/prefs";
import { useSync } from "@/state/sync";
import { testSource } from "@/sync/client";

export function errorKey(e: unknown, t: TFn, _type?: Source["type"]): string {
  const err = e as Error;
  if (err instanceof HttpError) return t("src.err.blocked", { c: err.status });
  if (err.message === "auth") return t("src.err.auth");
  if (err.message === "expired") return t("src.err.expired");
  return isElectron() ? t("src.err.network") : t("src.err.cors");
}

export function Onboarding() {
  const t = useT();
  const nav = useNavigate();
  const prefs = usePrefs();
  const isAr = prefs.lang === "ar";

  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [showPass, setShowPass] = useState(false);
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState<string | null>(null);
  const [cfg, setCfg] = useState<AkkrahAppConfig | null>(null);

  useEffect(() => {
    void getAppConfig().then(setCfg);
  }, []);

  const handleLogin = async (e: FormEvent) => {
    e.preventDefault();
    setErr(null);
    const u = username.trim();
    const p = password;
    if (!u || !p) {
      setErr(isAr ? "يرجى إدخال اسم المستخدم وكلمة المرور" : "Please enter your username and password.");
      return;
    }

    setBusy(true);
    try {
      const liveCfg = cfg ?? (await getAppConfig());
      const serverUrl = liveCfg.serverUrl;
      if (!serverUrl) {
        setErr(
          isAr
            ? "خدمة البث قيد التهيئة حالياً، يرجى المحاولة لاحقاً أو التواصل مع الدعم"
            : "Streaming service is being configured. Please try again later.",
        );
        return;
      }

      const candidate: Source = {
        ...emptySource(),
        name: "عكره TV",
        type: "xtream",
        server: serverUrl,
        username: u,
        password: p,
      };

      const res = await testSource(candidate);
      const saved: Source = {
        ...candidate,
        expDate: res.expDate,
        maxConnections: res.maxConnections,
        state: "new",
      };
      const id = await saveSource(saved);
      prefs.set({ activeSourceId: id });
      void useSync.getState().start({ ...saved, id }, { silent: true });
      nav("/", { replace: true });
    } catch (error) {
      const msg = (error as Error)?.message ?? "";
      if (msg === "auth") {
        setErr(isAr ? "اسم المستخدم أو كلمة المرور غير صحيحة" : "Incorrect username or password.");
      } else if (msg === "expired") {
        setErr(isAr ? "انتهت صلاحية اشتراكك، يرجى التجديد من متجر عكره" : "Your subscription has expired.");
      } else {
        setErr(errorKey(error, t, "xtream"));
      }
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="akkrah-login-page">
      <div className="akkrah-login-backdrop" aria-hidden="true" />

      <main className="akkrah-login-card" aria-label={isAr ? "تسجيل الدخول" : "Sign In"}>
        <div className="akkrah-login-brand">
          <img src="./logo.webp" alt="عكره TV" className="akkrah-login-logo" />
          <h1 className="akkrah-login-title">{isAr ? "عكره TV" : "Akkrah TV"}</h1>
          <p className="akkrah-login-sub">
            {isAr ? "سجل دخولك بحسابك للاستمتاع بالمشاهدة" : "Sign in with your account to start watching"}
          </p>
        </div>

        <form className="akkrah-login-form" onSubmit={(e) => void handleLogin(e)}>
          <div className="akkrah-field">
            <label htmlFor="akkrah-user" className="akkrah-label">
              {isAr ? "اسم المستخدم" : "Username"}
            </label>
            <input
              id="akkrah-user"
              type="text"
              className="akkrah-input"
              dir="ltr"
              autoComplete="username"
              autoFocus
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              placeholder={isAr ? "أدخل اسم المستخدم" : "Enter username"}
              disabled={busy}
            />
          </div>

          <div className="akkrah-field">
            <label htmlFor="akkrah-pass" className="akkrah-label">
              {isAr ? "كلمة المرور" : "Password"}
            </label>
            <div className="akkrah-pass-wrap">
              <input
                id="akkrah-pass"
                type={showPass ? "text" : "password"}
                className="akkrah-input"
                dir="ltr"
                autoComplete="current-password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="••••••••"
                disabled={busy}
              />
              <button
                type="button"
                className="akkrah-pass-toggle"
                onClick={() => setShowPass((v) => !v)}
                aria-label={showPass ? (isAr ? "إخفاء" : "Hide") : (isAr ? "إظهار" : "Show")}
                disabled={busy}
              >
                <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                  {showPass ? (
                    <>
                      <path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94" />
                      <path d="M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19" />
                      <line x1="1" y1="1" x2="23" y2="23" />
                    </>
                  ) : (
                    <>
                      <path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z" />
                      <circle cx="12" cy="12" r="3" />
                    </>
                  )}
                </svg>
              </button>
            </div>
          </div>

          {err && (
            <div className="akkrah-login-error" role="alert">
              {err}
            </div>
          )}

          <button type="submit" className="akkrah-login-btn" disabled={busy}>
            {busy ? (isAr ? "جاري تسجيل الدخول..." : "Signing in...") : (isAr ? "تسجيل الدخول" : "Sign In")}
          </button>
        </form>

        <footer className="akkrah-login-footer">
          <p className="akkrah-login-hint">
            {isAr ? "ليس لديك اشتراك؟ اطلب اشتراكك الآن من متجر عكره" : "Don't have an account? Order from Akkrah Store"}
          </p>
        </footer>
      </main>
    </div>
  );
}
