type DeviceState = {
  brightness: number;
  volume: number;
  keepScreenOn: boolean;
};
declare global {
  interface Window {
    KareDevice?: {
      getState(): string;
      systemDarkTheme?(): boolean;
      downloadStatus?(key: string): string;
      startDownload?(key: string, name: string, url: string): string;
      removeDownload?(key: string): string;
      shareDownload?(key: string): void;
      setBrightness(value: number): void;
      setVolume(value: number): void;
      exitFullscreen?(): void;
      toggleFullscreen?(): void;
      loadMedia?(url: string, resumeSeconds: number, live: boolean): void;
      loadMediaRequest?(
        url: string,
        resumeSeconds: number,
        live: boolean,
        requestId: string,
      ): void;
      getMediaState?(): string;
      goLiveMedia?(): void;
      playMedia?(): void;
      pauseMedia?(): void;
      seekMedia?(seconds: number, requestId: number): void;
      muteMedia?(muted: boolean): void;
      stopMedia?(): void;
      releaseMedia?(): void;
    };
  }
}
export function deviceState(): DeviceState | null {
  try {
    return window.KareDevice ? JSON.parse(window.KareDevice.getState()) : null;
  } catch {
    return null;
  }
}
export function setBrightness(value: number) {
  window.KareDevice?.setBrightness(Math.min(1, Math.max(0.05, value)));
}
export function setMediaVolume(value: number) {
  window.KareDevice?.setVolume(Math.min(1, Math.max(0, value)));
}
