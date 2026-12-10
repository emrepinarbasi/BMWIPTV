import { useEffect, useRef, useState } from "react";
import {
  ArrowLeft,
  Tv,
  Film,
  Clapperboard,
  Youtube,
  Play,
  Pause,
  SkipBack,
  SkipForward,
  Maximize,
  LoaderCircle,
  Search,
  History,
  Users,
} from "lucide-react";
import type { Item, Kind } from "../model";
import { loadWorkspace, saveWorkspace, type Workspace } from "../workspace";
import { attachNativeMedia } from "../native-media";
import "../device";
type Screen = {
  page: "home" | "youtube" | Kind | "episodes";
  title: string;
  items?: Item[];
  scroll?: number;
};
const home: Screen = { page: "home", title: "BMW IPTV" };
const labels: Record<Kind, string> = {
  live: "Canlı Yayın",
  movie: "Filmler",
  series: "Diziler",
};
const native = () =>
  window.KareDevice as NonNullable<typeof window.KareDevice> & {
    isAndroidAutoActive?: () => boolean;
    prepareMedia?: (json: string) => void;
    goHome?: () => void;
    openYouTube?: (path: string) => void;
  };
declare global {
  interface Window { __BMW_PENDING_MEDIA__?: Item; __BMW_PENDING_YOUTUBE__?: string; }
}
const carDisplay = new URLSearchParams(location.search).get("car") === "1";
export default function App() {
  const [autoActive, setAutoActive] = useState(false);
  const [pendingYouTube, setPendingYouTube] = useState("");
  useEffect(() => {
    const poll = () => setAutoActive(Boolean(native()?.isAndroidAutoActive?.()));
    poll(); const timer = setInterval(poll, 1000);return () => clearInterval(timer);
  }, []);
  const [workspace, setWorkspace] = useState<Workspace | null>(null),
    [loaded, setLoaded] = useState(false),
    [stack, setStack] = useState<Screen[]>([home]),
    [playing, setPlaying] = useState<Item | null>(null),
    [busy, setBusy] = useState(false),
    [error, setError] = useState(""),
    [limit, setLimit] = useState(80);
  const [form, setForm] = useState({
    name: "BMW IPTV",
    address: "",
    username: "",
    password: "",
  });
  const list = useRef<HTMLElement>(null),
    end = useRef<HTMLDivElement>(null),
    request = useRef(0);
  const screen = stack[stack.length - 1];
  const rows =
    screen.items ??
    workspace?.items.filter((i) => i.kind === screen.page) ??
    [];
  useEffect(() => {
    loadWorkspace().then((w) => {
      setWorkspace(w);
      setLoaded(true);
    });
  }, []);
  useEffect(() => {
    let alive = true;
    const media = async () => {
      const item = window.__BMW_PENDING_MEDIA__;
      if (!item?.id || !item.url) return;
      delete window.__BMW_PENDING_MEDIA__;
      const generation = ++request.current;
      const fresh = await loadWorkspace();
      if (!alive || generation !== request.current) return;
      setWorkspace(fresh);setBusy(false);setError("");setPendingYouTube("");
      setStack([home, {page:item.kind,title:labels[item.kind],
        items: item.kind === "series" ? [item] : undefined}]);
      setPlaying(item);
    };
    const youtube = () => {
      const url = window.__BMW_PENDING_YOUTUBE__;if (!url) return;
      delete window.__BMW_PENDING_YOUTUBE__;
      ++request.current;setBusy(false);setError("");setPlaying(null);
      setStack([home,{page:"youtube",title:"YouTube"}]);setPendingYouTube(url);
    };
    window.addEventListener("bmw:remote-media", media);
    window.addEventListener("bmw:remote-youtube", youtube);
    void media();youtube();
    return () => {alive=false;window.removeEventListener("bmw:remote-media",media);window.removeEventListener("bmw:remote-youtube",youtube);};
  }, []);
  useEffect(() => {
    if (!pendingYouTube) return;
    native()?.openYouTube?.(pendingYouTube);setPendingYouTube("");
  }, [pendingYouTube]);
  function back() {
    request.current++;
    setBusy(false);
    setError("");
    if (playing) {
      setPlaying(null);
      return;
    }
    if (stack.length > 1) {
      setStack((s) => s.slice(0, -1));
      return;
    }
    native()?.goHome?.();
  }
  const backRef = useRef(back);
  backRef.current = back;
  useEffect(() => {
    const fn = (e: KeyboardEvent) => {
      if (e.key === "Escape" || e.key === "BrowserBack") {
        e.preventDefault();
        backRef.current();
      }
    };
    window.addEventListener("keydown", fn);
    return () => window.removeEventListener("keydown", fn);
  }, []);
  useEffect(() => {
    setLimit(Math.max(80, Math.ceil((screen.scroll ?? 0) / 80) * 2));
    if (list.current) list.current.scrollTop = screen.scroll ?? 0;
  }, [screen]);
  useEffect(() => {
    if (!end.current) return;
    const o = new IntersectionObserver(
      (e) => {
        if (e.some((x) => x.isIntersecting)) setLimit((n) => n + 80);
      },
      { root: list.current, rootMargin: "400px" },
    );
    o.observe(end.current);
    return () => o.disconnect();
  }, [screen, limit, workspace]);
  function push(s: Screen) {
    setError("");
    const scroll = list.current?.scrollTop ?? 0;
    setStack((v) => [...v.slice(0, -1), { ...v[v.length - 1], scroll }, s]);
  }
  async function connect(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError("");
    try {
      const r = await fetch("/api/connect", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(form),
      });
      const d = await r.json();
      if (!r.ok) throw Error(d.error || "Bağlantı kurulamadı");
      const w: Workspace = {
        items: d.items,
        source: { token: d.token, name: d.name, liveFormat: d.liveFormat },
        form: { ...form, password: "" },
        savedAt: Date.now(),
      };
      await saveWorkspace(w);
      setWorkspace(w);
      setForm((f) => ({ ...f, password: "" }));
    } catch (e) {
      setError(e instanceof Error ? e.message : "Bağlantı kurulamadı");
    } finally {
      setBusy(false);
    }
  }
  async function select(i: Item) {
    if (i.kind !== "series" || i.url) {
      setPlaying(i);
      return;
    }
    const id = ++request.current;
    setBusy(true);
    setError("");
    try {
      const r = await fetch(
        `/api/episodes?token=${encodeURIComponent(workspace?.source?.token ?? "")}&id=${encodeURIComponent(i.seriesId ?? i.id.split(":").pop() ?? "")}`,
      );
      const d = await r.json();
      if (!r.ok) throw Error(d.error || "Bölümler alınamadı");
      if (id === request.current)
        push({ page: "episodes", title: i.name, items: d.items });
    } catch (e) {
      if (id === request.current)
        setError(e instanceof Error ? e.message : "Bölümler alınamadı");
    } finally {
      if (id === request.current) setBusy(false);
    }
  }
  function youtube(path: string) {
    if (native()?.openYouTube) native().openYouTube!(path);
    else window.open("https://m.youtube.com" + path, "_blank", "noopener");
  }
  const [query, setQuery] = useState("");
  if (!loaded)
    return (
      <div className="center">
        <LoaderCircle className="spin" />
      </div>
    );
  return (
    <>
      <header>
        <button aria-label="Geri" onClick={back}>
          <ArrowLeft />
        </button>
        <h1>{screen.title}</h1>
        {autoActive && <span className="auto-status">{carDisplay ? "Telefondan seçim yapabilirsin" : "Android Auto • Araçta oynat"}</span>}
      </header>
      {!workspace && screen.page !== "home" && screen.page !== "youtube" ? (
        <form className="login" onSubmit={connect}>
          <h2>Kaynak</h2>
          {(["address", "username", "password"] as const).map((k, n) => (
            <label key={k}>
              {["Adres", "Kullanıcı adı", "Şifre"][n]}
              <input
                required
                type={
                  k === "password"
                    ? "password"
                    : k === "address"
                      ? "url"
                      : "text"
                }
                autoCapitalize="none"
                autoCorrect="off"
                value={form[k]}
                onChange={(e) => setForm({ ...form, [k]: e.target.value })}
              />
            </label>
          ))}
          <button className="primary" disabled={busy}>
            Bağlan
          </button>
        </form>
      ) : (
        <main ref={list} key={screen.page + screen.title}>
          {screen.page === "home" ? (
            <div className="home">
              {(
                [
                  { page: "live", icon: Tv },
                  { page: "movie", icon: Film },
                  { page: "series", icon: Clapperboard },
                  { page: "youtube", icon: Youtube },
                ] as const
              ).map(({ page, icon: Icon }) => (
                <button
                  key={page}
                  onClick={() =>
                    push({
                      page,
                      title: page === "youtube" ? "YouTube" : labels[page],
                    })
                  }
                >
                  <Icon />
                  <span>{page === "youtube" ? "YouTube" : labels[page]}</span>
                </button>
              ))}
            </div>
          ) : screen.page === "youtube" ? (
            <div className="youtube">
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  youtube("/results?search_query=" + encodeURIComponent(query));
                }}
              >
                <input
                  aria-label="YouTube’da ara"
                  placeholder="Ara"
                  value={query}
                  onChange={(e) => setQuery(e.target.value)}
                />
                <button aria-label="Ara">
                  <Search />
                </button>
              </form>
              <button onClick={() => youtube("/feed/history")}>
                <History />
                Geçmiş
              </button>
              <button onClick={() => youtube("/feed/subscriptions")}>
                <Users />
                Abonelikler
              </button>
            </div>
          ) : (
            <div className="contents">
              {rows.slice(0, limit).map((i) => (
                <button
                  className="row"
                  key={i.id}
                  onClick={() => select(i)}
                  disabled={busy}
                >
                  {i.image ? (
                    <img
                      src={i.image}
                      loading="lazy"
                      alt=""
                      onError={(e) => {
                        e.currentTarget.style.visibility = "hidden";
                      }}
                    />
                  ) : (
                    <Tv />
                  )}
                  <span>{i.name}</span>
                  <Play size={19} />
                </button>
              ))}
              <div ref={end} className="sentinel" />
            </div>
          )}
        </main>
      )}
      {busy && (
        <div className="loading" role="status">
          <LoaderCircle className="spin" />
        </div>
      )}
      {error && (
        <button className="error" onClick={() => setError("")}>
          {error}
        </button>
      )}
      {playing && (
        <Player
          key={playing.id}
          item={playing}
          remote={autoActive && !carDisplay}
          close={() => setPlaying(null)}
          previous={() => {
            const n = rows.findIndex((i) => i.id === playing.id);
            if (n > 0) setPlaying(rows[n - 1]);
          }}
          next={() => {
            const n = rows.findIndex((i) => i.id === playing.id);
            if (n + 1 < rows.length) setPlaying(rows[n + 1]);
          }}
        />
      )}
    </>
  );
}
function Player({
  item,
  remote,
  close,
  previous,
  next,
}: {
  item: Item;
  remote: boolean;
  close: () => void;
  previous: () => void;
  next: () => void;
}) {
  const video = useRef<HTMLVideoElement>(null),
    timer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const [visible, setVisible] = useState(true),
    [paused, setPaused] = useState(false),
    [loading, setLoading] = useState(true),
    [failed, setFailed] = useState(false),
    [attempt, setAttempt] = useState(0),
    [position, setPosition] = useState(0),
    [duration, setDuration] = useState(0);
  function show() {
    setVisible(true);
    if (timer.current) clearTimeout(timer.current);
    timer.current = setTimeout(() => setVisible(false), 3500);
  }
  useEffect(() => {
    show();
    return () => {
      if (timer.current) clearTimeout(timer.current);
    };
  }, []);
  useEffect(() => {
    const v = video.current!;
    document.documentElement.classList.add("watching");
    let release: (() => void) | undefined;
    if (native()?.loadMedia) {
      native()?.prepareMedia?.(JSON.stringify(item));
      release = attachNativeMedia(v, item.url!, item.kind === "live");
    }
    else {
      v.src = item.url!;
      v.play().catch(() => setFailed(true));
    }
    return () => {
      release?.();
      v.removeAttribute("src");
      document.documentElement.classList.remove("watching");
    };
  }, [item, attempt]);
  return (
    <section className={"player" + (remote ? " remote" : "")} onPointerDown={show}>
      {remote && <p className="remote-message">Android Auto’da oynatılıyor<br/><small>Kanalı ve oynatmayı telefondan yönetebilirsin.</small></p>}
      <video
        ref={video}
        playsInline
        onPlaying={() => {
          setLoading(false);
          setPaused(false);
          setFailed(false);
        }}
        onWaiting={() => setLoading(true)}
        onPause={() => setPaused(true)}
        onError={() => {
          setFailed(true);
          setLoading(false);
        }}
        onTimeUpdate={() => {
          setPosition(video.current?.currentTime ?? 0);
          setDuration(video.current?.duration ?? 0);
        }}
      />
      {loading && !failed && <LoaderCircle className="spinner spin" />}
      {failed && (
        <button
          className="retry"
          onClick={() => {
            setFailed(false);
            setLoading(true);
            setAttempt((x) => x + 1);
          }}
        >
          Tekrar dene
        </button>
      )}
      <div className={"overlay " + (!visible ? "hidden" : "")}>
        <div className="playerhead">
          <button aria-label="Geri" onClick={close}>
            <ArrowLeft />
          </button>
          <h2>{item.name}</h2>
        </div>
        <div className="transport">
          {item.kind !== "live" &&
            Number.isFinite(duration) &&
            duration > 0 && (
              <input
                aria-label="Oynatma konumu"
                type="range"
                min="0"
                max={duration}
                value={position}
                onChange={(e) => {
                  video.current!.currentTime = Number(e.target.value);
                }}
              />
            )}
          <div>
            <button aria-label="Önceki" onClick={previous}>
              <SkipBack />
            </button>
            <button
              aria-label={paused ? "Oynat" : "Duraklat"}
              onClick={() => {
                const v = video.current!;
                v.paused ? v.play() : v.pause();
              }}
            >
              {paused ? <Play /> : <Pause />}
            </button>
            <button aria-label="Sonraki" onClick={next}>
              <SkipForward />
            </button>
            <button
              aria-label="Tam ekran"
              onClick={() => native()?.toggleFullscreen?.()}
            >
              <Maximize />
            </button>
          </div>
        </div>
      </div>
    </section>
  );
}
