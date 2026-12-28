import { registerPlugin } from "@capacitor/core";

const InvoiceSaver = registerPlugin("InvoiceSaver");

window.__nativeInvoiceSave = async (blob, filename) => {
  const dataUrl = await new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onerror = () => reject(reader.error || new Error("Could not read invoice image"));
    reader.onload = () => resolve(reader.result);
    reader.readAsDataURL(blob);
  });
  const data = String(dataUrl).split(",")[1];
  return InvoiceSaver.savePng({ filename, data });
};

// ---- In-app updates -------------------------------------------------------
const AppUpdater = registerPlugin("AppUpdater");

window.__nativeUpdate = {
  version: () => AppUpdater.getVersion(),
  install: async (url, onProgress) => {
    const handle = await AppUpdater.addListener("progress", e => onProgress && onProgress(e.percent));
    try { return await AppUpdater.downloadAndInstall({ url }); }
    finally { handle.remove(); }
  },
};
window.dispatchEvent(new Event("fsw-native-ready"));
