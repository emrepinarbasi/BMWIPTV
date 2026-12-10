export type Kind = "live" | "movie" | "series";
export type Item = {
  id: string;
  name: string;
  kind: Kind;
  category: string;
  categoryId: string;
  url?: string;
  image?: string;
  year?: string;
  description?: string;
  seriesId?: string;
  episode?: number;
  demo?: boolean;
};
export type Preference = {
  hidden?: boolean;
  name?: string;
  rank?: number;
  favorite?: boolean;
};
export type Preferences = Record<string, Preference>;
export const titles: Record<Kind, string> = {
  live: "Canlı TV",
  movie: "Filmler",
  series: "Diziler",
};
export const DEMO: Item[] = [
  {
    id: "demo-live-1",
    name: "Doğa ekranı",
    kind: "live",
    category: "Örnek yayınlar",
    categoryId: "demo-live",
    url: "/sample/bunny.mp4",
    description: "Oynatıcı denemesi • Gerçek canlı yayın değildir",
    demo: true,
  },
  {
    id: "demo-live-2",
    name: "Animasyon ekranı",
    kind: "live",
    category: "Örnek yayınlar",
    categoryId: "demo-live",
    url: "/sample/sintel.mp4",
    description: "Oynatıcı denemesi • Gerçek canlı yayın değildir",
    demo: true,
  },
  {
    id: "demo-movie-1",
    name: "Big Buck Bunny",
    kind: "movie",
    category: "Animasyon",
    categoryId: "demo-animation",
    url: "/sample/bunny.mp4",
    year: "2008",
    description:
      "Blender Foundation açık film örneği. Üç küçük yaramaz ve kocaman bir tavşanın hikâyesi.",
    demo: true,
  },
  {
    id: "demo-movie-2",
    name: "Sintel · Fragman",
    kind: "movie",
    category: "Fantastik",
    categoryId: "demo-fantasy",
    url: "/sample/sintel.mp4",
    year: "2010",
    description: "Blender Foundation açık filmi Sintel’in fragmanı.",
    demo: true,
  },
  {
    id: "demo-movie-3",
    name: "Kısa video örneği",
    kind: "movie",
    category: "Fantastik",
    categoryId: "demo-fantasy",
    url: "/sample/dream.mp4",
    description: "W3C üzerinde sunulan kısa oynatma örneği.",
    demo: true,
  },
  {
    id: "demo-series-1",
    name: "Açık film seçkisi",
    kind: "series",
    category: "Örnek seçki",
    categoryId: "demo-series",
    description: "Bölüm geçişini denemek için hazırlanmış örnek film seçkisi.",
    demo: true,
  },
];
export const demoEpisodes = () =>
  DEMO.filter((i) => i.kind === "movie").map((i, n) => ({
    ...i,
    id: `demo-episode-${n}`,
    kind: "series" as Kind,
    categoryId: "demo-series",
    episode: n + 1,
    name: `${n + 1}. bölüm · ${i.name}`,
  }));
export function displayName(i: Item, p: Preferences) {
  return p[i.id]?.name || i.name;
}
export function ordered(items: Item[], p: Preferences, hidden = false) {
  return items
    .map((item, index) => ({ item, rank: p[item.id]?.rank ?? index }))
    .filter(
      ({ item }) =>
        hidden || (!p[item.id]?.hidden && !p[`cat:${item.categoryId}`]?.hidden),
    )
    .sort((a, b) => a.rank - b.rank)
    .map(({ item }) => item);
}
export function displayCategory(i: Item, p: Preferences) {
  return p[`cat:${i.categoryId}`]?.name || i.category;
}
const alphabet = new Intl.Collator("tr", {
  numeric: true,
  sensitivity: "base",
});
export function alphabetical(
  items: Item[],
  p: Preferences,
  direction: "custom" | "asc" | "desc",
) {
  return direction === "custom"
    ? items
    : items
        .slice()
        .sort(
          (a, b) =>
            (direction === "asc" ? 1 : -1) *
            alphabet.compare(displayName(a, p), displayName(b, p)),
        );
}
export function clock(seconds: number) {
  if (!Number.isFinite(seconds)) return "00:00";
  const n = Math.max(0, Math.floor(seconds));
  return `${Math.floor(n / 3600) ? `${Math.floor(n / 3600)}:` : ""}${String(Math.floor(n / 60) % 60).padStart(2, "0")}:${String(n % 60).padStart(2, "0")}`;
}
export function stored<T>(key: string, fallback: T): T {
  try {
    return JSON.parse(localStorage.getItem(key) || "null") ?? fallback;
  } catch {
    return fallback;
  }
}
