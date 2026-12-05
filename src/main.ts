import { Capacitor } from "@capacitor/core";
import "@fontsource-variable/inter/wght.css";
import { Buffer } from "buffer";
Object.assign(globalThis, { Buffer });
import { createApp } from "vue";
import App from "./App.vue";
import "./styles.css";
import { restoreTheme } from "./services/theme";

restoreTheme().then(() => createApp(App).mount("#app"));

if (
  import.meta.env.PROD &&
  !Capacitor.isNativePlatform() &&
  "serviceWorker" in navigator
) {
  window.addEventListener("load", () =>
    navigator.serviceWorker.register("/sw.js").catch(console.error),
  );
}
