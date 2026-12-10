import type { Item } from "./model";
export type Workspace = {
  items: Item[];
  source: {
    name: string;
    token: string;
    liveFormat?: "hls" | "mpegts";
    expiresAt?: string | null;
  } | null;
  form: { name: string; address: string; username: string; password: string };
  page?: string;
  category?: string;
  query?: string;
  savedAt: number;
};
declare global {
  interface Window {
    __KARE_BOOT__?: Workspace | null;
  }
}
async function db() {
  return new Promise<IDBDatabase>((resolve, reject) => {
    const r = indexedDB.open("kare-app", 1);
    r.onupgradeneeded = () => {
      if (!r.result.objectStoreNames.contains("workspace"))
        r.result.createObjectStore("workspace");
    };
    r.onsuccess = () => resolve(r.result);
    r.onerror = () => reject(r.error);
  });
}
export async function loadWorkspace(): Promise<Workspace | null> {
  try {
    const database = await db();
    return await new Promise((resolve, reject) => {
      const tx = database.transaction("workspace"),
        r = tx.objectStore("workspace").get("active");
      r.onsuccess = () => resolve(r.result || null);
      r.onerror = () => reject(r.error);
      tx.oncomplete = () => database.close();
    });
  } catch {
    return null;
  }
}
export async function saveWorkspace(value: Workspace) {
  const database = await db();
  await new Promise<void>((resolve, reject) => {
    const tx = database.transaction("workspace", "readwrite");
    tx.objectStore("workspace").put(
      { ...value, form: { ...value.form, password: "" } },
      "active",
    );
    tx.oncomplete = () => {
      database.close();
      resolve();
    };
    tx.onerror = () => {
      database.close();
      reject(tx.error);
    };
  });
}
