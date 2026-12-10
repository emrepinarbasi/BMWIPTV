/** Keep the shared player controls while Android owns decoding and buffering. */
export function attachNativeMedia(
  video: HTMLVideoElement,
  url: string,
  live = false,
  resumeSeconds = 0,
) {
  const bridge = window.KareDevice!;
  const target = new URL(url, location.href);
  const absolute = target.href;
  const requestId = bridge.loadMediaRequest ? crypto.randomUUID() : null;
  let seekId = 0;
  let disposed = false,
    metadata = false,
    ended = false,
    hadData = false,
    lastPlaying = false;
  const state = {
    readyState: 0,
    currentTime: 0,
    duration: NaN,
    paused: false,
    seeking: false,
    muted: video.muted,
    error: null as MediaError | null,
    videoWidth: 0,
    videoHeight: 0,
    buffered: 0,
    seekStart: 0,
    seekEnd: 0,
  };
  const ranges = (end: number) => ({
    length: Number.isFinite(end) && end > 0 ? 1 : 0,
    start: () => 0,
    end: () => (Number.isFinite(end) ? end : 0),
  });
  const old = new Map<string, PropertyDescriptor | undefined>();
  function own(name: string, descriptor: PropertyDescriptor) {
    old.set(name, Object.getOwnPropertyDescriptor(video, name));
    Object.defineProperty(video, name, { configurable: true, ...descriptor });
  }
  const emit = (name: string) => {
    if (!disposed) video.dispatchEvent(new Event(name));
  };
  for (const key of [
    "readyState",
    "duration",
    "paused",
    "seeking",
    "error",
    "videoWidth",
    "videoHeight",
  ] as const)
    own(key, { get: () => state[key] });
  own("currentTime", {
    get: () => state.currentTime,
    set: (seconds: number) => {
      if (!Number.isFinite(seconds)) return;
      state.currentTime = Math.max(
        0,
        Math.min(
          seconds,
          Number.isFinite(state.duration) ? state.duration : seconds,
        ),
      );
      state.seeking = true;
      emit("seeking");
      bridge.seekMedia?.(state.currentTime, ++seekId);
    },
  });
  own("muted", {
    get: () => state.muted,
    set: (value: boolean) => {
      state.muted = !!value;
      bridge.muteMedia?.(state.muted);
    },
  });
  own("seekable", {
    get: () =>
      live
        ? {
            length: state.seekEnd > state.seekStart ? 1 : 0,
            start: () => state.seekStart,
            end: () => state.seekEnd,
          }
        : ranges(state.duration),
  });
  own("buffered", { get: () => ranges(state.buffered) });
  own("play", {
    value: () => {
      state.paused = false;
      bridge.playMedia?.();
      emit("play");
      if (state.readyState < 2) emit("waiting");
      return Promise.resolve();
    },
  });
  own("pause", {
    value: () => {
      state.paused = true;
      bridge.pauseMedia?.();
      emit("pause");
    },
  });
  own("load", { value: () => {} });
  document.documentElement.classList.add("native-media-active");
  if (requestId)
    bridge.loadMediaRequest?.(absolute, resumeSeconds, live, requestId);
  else bridge.loadMedia?.(absolute, resumeSeconds, live);
  bridge.muteMedia?.(state.muted);
  emit("loadstart");
  const poll = setInterval(() => {
    if (disposed) return;
    let data: any;
    try {
      data = JSON.parse(bridge.getMediaState?.() || "{}");
    } catch {
      return;
    }
    // A just-selected channel must not inherit the previous channel's error/frame.
    if (requestId && data.loadId !== requestId) return;
    video.dataset.liveEdge = data.atLive ? "true" : "false";
    const wasSeeking = state.seeking;
    state.readyState = data.ready || 0;
    state.seekStart = data.seekStart || 0;
    state.seekEnd = data.seekEnd || 0;
    state.duration = live
      ? state.seekEnd || Infinity
      : data.duration > 0
        ? data.duration
        : NaN;
    state.videoWidth = data.width || 0;
    state.videoHeight = data.height || 0;
    state.buffered = data.buffered || 0;
    if ((data.seekId || 0) >= seekId) {
      state.currentTime = data.position || 0;
      state.seeking = !!data.seeking;
    }
    if (data.error && !state.error) {
      state.error = {
        code: data.error,
        message: data.errorMessage || "Android oynatıcı bu kaynağı açamadı.",
      } as MediaError;
      emit("error");
    }
    if (!metadata && state.duration > 0) {
      metadata = true;
      emit("loadedmetadata");
      emit("durationchange");
    }
    if (state.readyState >= 2) {
      if (!hadData) {
        hadData = true;
        emit("loadeddata");
      }
      emit("canplay");
      if (data.playing && !lastPlaying) {
        state.paused = false;
        emit("play");
        emit("playing");
      }
    } else if (metadata && !state.paused) emit("waiting");
    if (wasSeeking && !state.seeking) emit("seeked");
    lastPlaying = !!data.playing;
    emit("progress");
    emit("timeupdate");
    if (data.ended && !ended) {
      ended = true;
      state.paused = true;
      emit("ended");
    }
  }, 50);
  return () => {
    disposed = true;
    delete video.dataset.liveEdge;
    clearInterval(poll);
    if (bridge.stopMedia) bridge.stopMedia();
    else bridge.releaseMedia?.();
    document.documentElement.classList.remove("native-media-active");
    for (const [key, descriptor] of old) {
      if (descriptor) Object.defineProperty(video, key, descriptor);
      else delete (video as any)[key];
    }
  };
}
