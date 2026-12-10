const { contextBridge, ipcRenderer } = require("electron");

const on = (channel) => (fn) => {
  const handler = (_e, data) => fn(data);
  ipcRenderer.on(channel, handler);
  return () => ipcRenderer.removeListener(channel, handler);
};

contextBridge.exposeInMainWorld("cat", {
  getSettings: () => ipcRenderer.invoke("get-settings"),
  setSettings: (s) => ipcRenderer.invoke("set-settings", s),
  send: (content) => ipcRenderer.invoke("send", content),
  stop: () => ipcRenderer.invoke("stop"),
  reset: () => ipcRenderer.invoke("reset"),
  snapScreen: () => ipcRenderer.invoke("snap-screen"),
  openModelsFolder: () => ipcRenderer.invoke("open-models-folder"),
  showFile: (p) => ipcRenderer.invoke("show-file", p),
  modelBuilt: (data) => ipcRenderer.send("model-built", data),
  onEvent: on("agent-event"),
  onBuildModel: on("build-model"),
  onModelSaved: on("model-saved"),
  // overlay
  onCard: on("card"),
  onHighlight: on("highlight"),
  onClear: on("clear"),
  onStatus: on("status"),
  platform: process.platform,
});
