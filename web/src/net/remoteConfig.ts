import { fetchAndActivate, getBoolean, getString } from "firebase/remote-config";
import { getFirebaseRemoteConfig } from "./firebase";

export interface AkkrahAppConfig {
  serverUrl: string;
  storeUrl: string;
  whatsappSupport: string;
  announcementText: string;
  announcementActive: boolean;
}

const CACHE_KEY = "akkrah.remoteConfig.v1";

const DEFAULT_CONFIG: AkkrahAppConfig = {
  serverUrl: String(import.meta.env.VITE_DEFAULT_SERVER_URL ?? "").trim().replace(/\/+$/, ""),
  storeUrl: String(import.meta.env.VITE_STORE_URL ?? "https://salla.sa").trim(),
  whatsappSupport: String(import.meta.env.VITE_WHATSAPP_SUPPORT ?? "").trim(),
  announcementText: "",
  announcementActive: false,
};

function readCached(): Partial<AkkrahAppConfig> {
  try {
    const raw = localStorage.getItem(CACHE_KEY);
    return raw ? (JSON.parse(raw) as Partial<AkkrahAppConfig>) : {};
  } catch {
    return {};
  }
}

function writeCached(cfg: AkkrahAppConfig): void {
  try {
    localStorage.setItem(CACHE_KEY, JSON.stringify(cfg));
  } catch {
    // ignore storage errors on restricted TV environments
  }
}

/**
 * Fetches dynamic app configuration (serverUrl, storeUrl, announcements)
 * from Firebase Remote Config with localStorage cache + .env fallback.
 */
export async function getAppConfig(): Promise<AkkrahAppConfig> {
  const cached = readCached();
  const base: AkkrahAppConfig = {
    serverUrl: (cached.serverUrl || DEFAULT_CONFIG.serverUrl).replace(/\/+$/, ""),
    storeUrl: cached.storeUrl || DEFAULT_CONFIG.storeUrl,
    whatsappSupport: cached.whatsappSupport || DEFAULT_CONFIG.whatsappSupport,
    announcementText: cached.announcementText || DEFAULT_CONFIG.announcementText,
    announcementActive: Boolean(cached.announcementActive),
  };

  try {
    const rc = getFirebaseRemoteConfig();
    if (rc) {
      await fetchAndActivate(rc);
      const merged: AkkrahAppConfig = {
        serverUrl: (getString(rc, "serverUrl").trim() || base.serverUrl).replace(/\/+$/, ""),
        storeUrl: getString(rc, "storeUrl").trim() || base.storeUrl,
        whatsappSupport: getString(rc, "whatsappSupport").trim() || base.whatsappSupport,
        announcementText: getString(rc, "announcementText").trim(),
        announcementActive: getBoolean(rc, "announcementActive"),
      };
      writeCached(merged);
      return merged;
    }
  } catch {
    // Fall back to cached / default config if offline or Remote Config not yet deployed
  }

  return base;
}

export async function getServerUrl(): Promise<string> {
  const cfg = await getAppConfig();
  return cfg.serverUrl;
}
