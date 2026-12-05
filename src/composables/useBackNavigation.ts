import { onMounted, onUnmounted } from "vue";
import { Capacitor, type PluginListenerHandle } from "@capacitor/core";
import { App } from "@capacitor/app";

export function useBackNavigation(goBack: () => boolean) {
  let listener: PluginListenerHandle,
    disposed = false;
  function escape(event: KeyboardEvent) {
    if (event.key === "Escape" && !event.repeat && goBack())
      event.preventDefault();
  }
  onMounted(async () => {
    window.addEventListener("keydown", escape);
    if (Capacitor.getPlatform() === "android") {
      listener = await App.addListener("backButton", async () => {
        if (!goBack()) await App.minimizeApp();
      });
      if (disposed) await listener.remove();
    }
  });
  onUnmounted(() => {
    disposed = true;
    window.removeEventListener("keydown", escape);
    listener?.remove();
  });
}
