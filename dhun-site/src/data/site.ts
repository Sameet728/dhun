export const LINKS = {
  website: "https://sameetpisal.online",
  websiteLabel: "sameetpisal.online",
  github: "https://github.com/Sameet728",
  githubLabel: "github.com/Sameet728",
  apk: "/dhun.apk",
} as const;

export const BUILD = {
  version: "1.0.0",
  versionCode: 1,
  sizeMb: 21.5,
  sizeBytes: "22,565,727 bytes",
  packageName: "com.sangeet.music",
  minSdk: "Android 8.0 (API 26)",
  targetSdk: "API 34",
  sha256: "2e3a9c0129bc8ef7a12dcceb20b4823cccedc30e4dfe0ea31b07d36c9a4302e8",
  signing: "Debug-signed personal build",
  tests: 123,
  built: "23 October 2026",
} as const;

export type Screen = {
  src: string;
  alt: string;
  label: string;
};

export const SCREENS: Record<string, Screen> = {
  listenNow: {
    src: "/screens/listen-now.webp",
    alt: "Dhun's Listen Now page in light theme with Recently played and Made for You rows",
    label: "Listen Now",
  },
  player: {
    src: "/screens/player.webp",
    alt: "Dhun's full-screen player for Shararat from Dhurandhar over an artwork-driven backdrop",
    label: "Player",
  },
  homeDark: {
    src: "/screens/home-dark.webp",
    alt: "Dark theme Listen Now led by a Because you listened to Shashwat Sachdev row and Your artists",
    label: "Because you listened to…",
  },
  homeAlt: {
    src: "/screens/home-alt.webp",
    alt: "Dhun's Listen Now page with the mini player docked above the navigation",
    label: "Mini player",
  },
  searchSuggest: {
    src: "/screens/search-suggest.webp",
    alt: "Dhun search showing live suggestions for arijit singh with the keyboard open",
    label: "Suggestions",
  },
  playNow: {
    src: "/screens/play-now.webp",
    alt: "Dhun search Top Results for arijit singh with a track already playing below",
    label: "Top results",
  },
  options: {
    src: "/screens/options.webp",
    alt: "Dhun's song options sheet with play now, play next, add to queue, favourites, similar mix, artist and share",
    label: "Song actions",
  },
  settings: {
    src: "/screens/settings.webp",
    alt: "Dhun's settings page with appearance choice, music languages and a focus-on-my-languages switch",
    label: "Settings",
  },
  dock: {
    src: "/screens/dock.webp",
    alt: "Dhun's player for Love Me Like You Do with transport controls and the connected Bluetooth device",
    label: "Connected device",
  },
};

export const WHY = [
  {
    icon: "glass",
    title: "Glass you can feel",
    body:
      "Every surface runs a real backdrop refraction — blur, saturation, accent-tinted rim light and a cached path fill — not a translucent rectangle faking it. Light and dark themes are both authored, and the glass picks up your accent.",
  },
  {
    icon: "brain",
    title: "An engine, not a shuffle button",
    body:
      "Dhun logs every real listening event — played, skipped, liked — with a 30-second floor so half-heard tracks barely count and 2-second flings don't count as dislike. Retrieval, filters, scoring and a diversity pass run on that history.",
  },
  {
    icon: "bolt",
    title: "It starts when you press play",
    body:
      "Each track is resolved once and cached, the next one is prefetched, and seeking never re-resolves the media item. Queue and history serialisation runs on the IO dispatcher so the main thread stays free to draw.",
  },
  {
    icon: "download",
    title: "Offline that is actually offline",
    body:
      "Tracks download to real files with live percent progress in the notification, and the player reads them from disk when the network drops. No cloud, no sync, no subscription tier.",
  },
  {
    icon: "lyrics",
    title: "Time-synced lyrics",
    body:
      "Line-timed lyrics scroll under an artwork-derived backdrop that keeps its own contrast so the words stay readable, with a plain-text fallback when timing is unavailable.",
  },
  {
    icon: "infinity",
    title: "A queue that never ends",
    body:
      "Up Next keeps extending itself from the engine while you listen, reorders by drag, and survives a restart — restored at the exact position, waiting rather than auto-playing over you.",
  },
];

export type TourStep = {
  kicker: string;
  rail: string;
  title: string;
  body: string;
  bullets: string[];
  screens: Screen[];
};

export const TOUR: TourStep[] = [
  {
    kicker: "01 — Home",
    rail: "Home",
    title: "Listen Now, built from what you actually heard",
    body:
      "The feed is generated, not curated by hand. Continuation cards, mixes and mood rows all resolve against the catalogue, so every tile wears real artwork from a real track list.",
    bullets: [
      "Because-you-listened-to rows from your own event history",
      "Mood blocks carry catalogue covers, never invented gradients",
      "Recency-weighted taste profile with a 14-day half-life",
    ],
    screens: [SCREENS.listenNow, SCREENS.homeAlt],
  },
  {
    kicker: "02 — Engine",
    rail: "Engine",
    title: "Calm evenings don't get party tracks",
    body:
      "Recommendations follow the mood of the current track and your stated language preference. Strict mode filters the candidate pool before scoring; a diversity pass keeps the feed from collapsing into one artist.",
    bullets: [
      "Retrieval → filters → scoring → selection, as separate tested units",
      "Skip and short-play events push a track down, not just aside",
      "123 JVM unit tests pin the engine's decisions",
    ],
    screens: [SCREENS.homeDark],
  },
  {
    kicker: "03 — Player",
    rail: "Player",
    title: "One continuous surface, no jump cuts",
    body:
      "The mini dock, the half sheet and the full player are the same view interpolating. Drag it, flick it, release it mid-travel — the gesture owns the animation instead of a canned transition fighting your finger.",
    bullets: [
      "Artwork-derived colour and blur behind the whole page",
      "Shuffle, repeat modes, speed control and a track-end sleep timer",
      "Like animation and scrubber both driven by the live position",
    ],
    screens: [SCREENS.player, SCREENS.dock],
  },
  {
    kicker: "04 — Search",
    rail: "Search",
    title: "Results while you are still typing",
    body:
      "Suggestions appear while you are still typing, recents persist, and results page in with a View more affordance rather than dumping a thousand rows into a lazy list at once.",
    bullets: [
      "Songs, albums and artists in one unified result set",
      "Top result pinned with artwork, the rest as a dense list",
      "Paginated so the first paint stays instant",
    ],
    screens: [SCREENS.searchSuggest, SCREENS.playNow],
  },
  {
    kicker: "05 — Actions",
    rail: "Actions",
    title: "Every row on the sheet does something real",
    body:
      "Long-press any track and the sheet that opens lists things the app can actually do right now. Nothing is greyed out for looks, and nothing opens a toast saying the feature is unavailable.",
    bullets: [
      "Play now, play next, add to queue and favourites",
      "Start a similar-songs mix from the engine, not a random radio",
      "View artist, share, download for offline, and open synced lyrics",
    ],
    screens: [SCREENS.options],
  },
  {
    kicker: "06 — You",
    rail: "You",
    title: "Five accent palettes, three themes, your languages",
    body:
      "Rose, Ocean, Violet, Emerald and Amber each re-tint the glass, gradients and controls rather than just the buttons. Light, dark and system all render the same surfaces properly.",
    bullets: [
      "Accent propagates into the liquid-glass engine itself",
      "Music language preference with an optional strict mode",
      "Battery-optimisation shortcut when the OS is killing playback",
    ],
    screens: [SCREENS.settings],
  },
];

export const GALLERY = [
  SCREENS.listenNow,
  SCREENS.player,
  SCREENS.homeDark,
  SCREENS.searchSuggest,
  SCREENS.playNow,
  SCREENS.options,
  SCREENS.dock,
  SCREENS.settings,
  SCREENS.playNow,
  SCREENS.homeAlt,
];

export const STACK = [
  { name: "Kotlin 1.9", note: "application + tests" },
  { name: "Jetpack Compose", note: "Material 3, BOM 2024.02" },
  { name: "Media3 ExoPlayer", note: "1.2.1, session + notification" },
  { name: "Coroutines + Flow", note: "state streams, IO dispatch" },
  { name: "Coil + Palette", note: "artwork and colour extraction" },
  { name: "OkHttp", note: "network client" },
];

export const TRUTHS = [
  {
    label: "Tracking SDKs",
    value: "0",
    body: "The dependency graph is AndroidX, Coil, OkHttp, Media3, Palette and coroutines. Nothing phones home about you.",
  },
  {
    label: "Accounts required",
    value: "0",
    body: "No sign-in, no pairing, no telemetry identifier. Install it and press play.",
  },
  {
    label: "API keys or paid services",
    value: "None",
    body: "No key to paste, no account to link, no paid backend to keep alive. The APK is the entire product.",
  },
  {
    label: "Ads in the UI",
    value: "0",
    body: "There is no ad SDK compiled in, so there is nothing to load an advert.",
  },
];

export const PERMISSIONS = [
  { name: "INTERNET", why: "Streaming and catalogue search." },
  { name: "ACCESS_NETWORK_STATE", why: "Deciding when to fall back to downloaded files." },
  { name: "WAKE_LOCK", why: "Keeping audio alive with the screen off." },
  { name: "FOREGROUND_SERVICE", why: "The playback service Android requires." },
  { name: "FOREGROUND_SERVICE_MEDIA_PLAYBACK", why: "So Android classifies it as media, not a sneaky background task." },
  { name: "POST_NOTIFICATIONS", why: "The player and download-progress notifications." },
];

export const FAQ = [
  {
    q: "Is it really free?",
    a: "Yes. No subscription, no in-app purchase, no ads, no tracking SDK. The APK is the whole app.",
  },
  {
    q: "Does my listening history leave the device?",
    a: "No. Events, taste profile, downloads, likes, recents and queue state are stored in on-device SharedPreferences. There is no account to sync to and no analytics endpoint compiled in.",
  },
  {
    q: "Why side-load instead of a Play Store listing?",
    a: "This is a debug-signed personal build published as a file, not a store release. Android will ask you to allow installs from this source, and installing it replaces any earlier Dhun install rather than conflicting with it.",
  },
  {
    q: "Will it play offline?",
    a: "Downloaded tracks play from storage with no network. Downloads carry live percent progress in the notification, and the player switches to the local file when one exists.",
  },
  {
    q: "Why are there no fake stats or empty states I have to click past?",
    a: "Because invented numbers would be a lie. Anything on screen — artwork, chart contents, recommendation rows — is resolved from the live catalogue or from what you actually listened to. When there is genuinely nothing to show, the app says so instead of padding the page.",
  },
  {
    q: "What phones does it run on?",
    a: "Android 8.0 (API 26) and newer, built against API 34. It is validated on a OnePlus Nord CE5 with a 121 Hz display, and the glass paths are tuned so blur costs GPU rather than the main thread.",
  },
  {
    q: "Can I see the code?",
    a: "The project is on Sameet's GitHub. Source, module layout and the engine's decision tests are all readable.",
  },
];
