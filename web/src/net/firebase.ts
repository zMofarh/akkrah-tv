import { initializeApp, getApps, type FirebaseApp } from "firebase/app";
import { getRemoteConfig, type RemoteConfig } from "firebase/remote-config";
import { getFirestore, type Firestore } from "firebase/firestore";

const firebaseConfig = {
  apiKey: "AIzaSyA1uL03_NjX95QZNZHzhcAJ4zpGgCEsdiU",
  authDomain: "akkrah-ab4e7.firebaseapp.com",
  projectId: "akkrah-ab4e7",
  storageBucket: "akkrah-ab4e7.firebasestorage.app",
  messagingSenderId: "352206567624",
  appId: "1:352206567624:web:f21fe86d6cc6283a084dfd",
  measurementId: "G-SKT6DX947F",
};

let appInstance: FirebaseApp | null = null;
let rcInstance: RemoteConfig | null = null;
let dbInstance: Firestore | null = null;

export function getFirebaseApp(): FirebaseApp {
  if (!appInstance) {
    appInstance = getApps().length ? getApps()[0]! : initializeApp(firebaseConfig);
  }
  return appInstance;
}

export function getFirebaseRemoteConfig(): RemoteConfig | null {
  try {
    if (!rcInstance) {
      rcInstance = getRemoteConfig(getFirebaseApp());
      rcInstance.settings.minimumFetchIntervalMillis = 300_000; // 5 minutes
      rcInstance.defaultConfig = {
        serverUrl: String(import.meta.env.VITE_DEFAULT_SERVER_URL ?? "").trim(),
        storeUrl: String(import.meta.env.VITE_STORE_URL ?? "https://salla.sa").trim(),
        whatsappSupport: String(import.meta.env.VITE_WHATSAPP_SUPPORT ?? "").trim(),
        announcementText: "",
        announcementActive: false,
      };
    }
    return rcInstance;
  } catch {
    return null;
  }
}

export function getFirebaseDb(): Firestore | null {
  try {
    if (!dbInstance) {
      dbInstance = getFirestore(getFirebaseApp());
    }
    return dbInstance;
  } catch {
    return null;
  }
}
