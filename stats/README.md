# SzfvBusz névtelen statisztika

Egy Cloudflare Worker és egy D1 adatbázis, amely megszámolja, nagyjából hányan használják az
alkalmazást, és melyik verziót. Az app ezt naponta legfeljebb egyszer hívja meg
(`app/src/main/java/hu/szfvbus/data/UsageStats.kt`).

## Mit tárol

Egyetlen táblát (`schema.sql`): napi összesítést platformonként, verziónként és csatornánként.

- `pings`: aznapi jelzések, vagyis aznap aktív készülékek;
- `month_first`: a hónap első jelzései, ezek havi összege a havi aktív készülékek száma;
- `new_installs`: új telepítések első jelzései.

Egyedi jelzést, IP-címet, azonosítót nem tárol, és a Worker naplózása ki van kapcsolva.
A `debug` csatorna a fejlesztői buildeké, hogy a tesztelés ne torzítsa a számokat.

## Végpontok

- `POST /ping`: a jelzés, például
  `{"platform":"android","version":"0.6.4","channel":"release","firstOfMonth":true,"newInstall":false}`.
  Minden más alakú kérést elutasít.
- `GET /stats?key=<STATS_KEY>`: összesítés JSON-ban (utolsó 30 nap, havi aktív, verziók az
  utolsó 7 napban). `&channel=debug` a debug buildeké. Rossz kulcsra 404.

## Telepítés

Node.js kell hozzá; a parancsokat ebben a mappában kell futtatni.

```sh
npx wrangler login                                   # böngészőben belépés a Cloudflare-fiókba
npx wrangler d1 create szfvbusz-stats                # kiírja a database_id-t: másold a wrangler.toml-ba
npx wrangler d1 execute szfvbusz-stats --remote --file schema.sql
npx wrangler secret put STATS_KEY                    # a /stats titkos kulcsa, bármilyen hosszú véletlen szöveg
npx wrangler deploy                                  # a wrangler.toml szerinti saját címre: szfvbusz-stats.quaternion.hu
```

A cím `/ping` végű változata a `UsageStats.ENDPOINT` állandó. A `workers.dev` cím ki van kapcsolva.

Helyi kipróbálás fiók nélkül: `npx wrangler d1 execute szfvbusz-stats --local --file schema.sql`,
egy `.dev.vars` fájl `STATS_KEY=...` sorral, majd `npx wrangler dev --local`.

## Lekérdezés a Cloudflare felületén

A D1 adatbázis Console fülén közvetlenül is lehet SQL-t futtatni, például:

```sql
SELECT day, SUM(pings) AS aktiv FROM daily WHERE channel = 'release' GROUP BY day ORDER BY day DESC;
```
