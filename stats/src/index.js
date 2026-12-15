// Az SzfvBusz névtelen használati statisztikája: Cloudflare Worker és D1 adatbázis.
//
// POST /ping   Az alkalmazás napi jelzése. Csak napi összesítő számlálókat növel; az egyedi jelzést, az
//              IP-címet és minden más kérésadatot eldob.
// GET  /stats  Összesítés JSON-ban, a STATS_KEY titkos kulccsal: /stats?key=...

const PLATFORMS = new Set(["android"]);
const CHANNELS = new Set(["release", "debug"]);
const VERSION = /^\d{1,3}\.\d{1,3}\.\d{1,3}$/;
const MAX_BODY = 512;

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname === "/ping" && request.method === "POST") return ping(request, env);
    if (url.pathname === "/stats" && request.method === "GET") return stats(url, env);
    return new Response("Not found", { status: 404 });
  },
};

/** A mai nap (yyyy-MM-dd) budapesti idő szerint, ahogy az alkalmazás is számolja. */
function today() {
  return new Intl.DateTimeFormat("sv-SE", { timeZone: "Europe/Budapest" }).format(new Date());
}

async function ping(request, env) {
  const text = await request.text();
  if (text.length > MAX_BODY) return new Response("Too large", { status: 413 });
  let body;
  try {
    body = JSON.parse(text);
  } catch {
    return new Response("Bad JSON", { status: 400 });
  }
  // Csak az ismert, pontosan ilyen alakú mezőket fogadjuk el; minden mást elutasítunk.
  const { platform, version, channel, firstOfMonth, newInstall } = body ?? {};
  if (
    !PLATFORMS.has(platform) ||
    typeof version !== "string" || !VERSION.test(version) ||
    !CHANNELS.has(channel) ||
    typeof firstOfMonth !== "boolean" ||
    typeof newInstall !== "boolean"
  ) {
    return new Response("Bad ping", { status: 400 });
  }
  await env.DB.prepare(
    `INSERT INTO daily (day, platform, version, channel, pings, month_first, new_installs)
     VALUES (?1, ?2, ?3, ?4, 1, ?5, ?6)
     ON CONFLICT (day, platform, version, channel) DO UPDATE SET
       pings = pings + 1,
       month_first = month_first + excluded.month_first,
       new_installs = new_installs + excluded.new_installs`,
  ).bind(today(), platform, version, channel, firstOfMonth ? 1 : 0, newInstall ? 1 : 0).run();
  return new Response(null, { status: 204 });
}

async function stats(url, env) {
  if (!env.STATS_KEY || url.searchParams.get("key") !== env.STATS_KEY) {
    return new Response("Not found", { status: 404 });
  }
  const channel = CHANNELS.has(url.searchParams.get("channel")) ? url.searchParams.get("channel") : "release";
  const month = today().slice(0, 7);
  const [days, months, versions] = await env.DB.batch([
    // Az utolsó 30 nap: napi aktív készülékek és új telepítések, platformonként.
    env.DB.prepare(
      `SELECT day, platform, SUM(pings) AS active, SUM(new_installs) AS new_installs
       FROM daily WHERE channel = ?1 AND day >= date('now', '-30 days')
       GROUP BY day, platform ORDER BY day DESC, platform`,
    ).bind(channel),
    // Havi aktív készülékek: a hónap első jelzéseinek összege.
    env.DB.prepare(
      `SELECT substr(day, 1, 7) AS month, platform, SUM(month_first) AS active, SUM(new_installs) AS new_installs
       FROM daily WHERE channel = ?1
       GROUP BY month, platform ORDER BY month DESC, platform`,
    ).bind(channel),
    // A verziók megoszlása az utolsó 7 napban.
    env.DB.prepare(
      `SELECT platform, version, SUM(pings) AS pings
       FROM daily WHERE channel = ?1 AND day >= date('now', '-7 days')
       GROUP BY platform, version ORDER BY pings DESC`,
    ).bind(channel),
  ]);
  return Response.json({
    channel,
    currentMonth: month,
    days: days.results,
    months: months.results,
    versionsLast7Days: versions.results,
  });
}
