-- A névtelen statisztika egyetlen táblája: csak napi összesítések, egy sor naponta platformonként,
-- verziónként és csatornánként. Egyedi jelzést, IP-címet vagy azonosítót nem tárolunk.
CREATE TABLE IF NOT EXISTS daily (
    day TEXT NOT NULL,               -- yyyy-MM-dd, budapesti idő szerint
    platform TEXT NOT NULL,          -- android
    version TEXT NOT NULL,           -- pl. 0.6.4
    channel TEXT NOT NULL,           -- release vagy debug
    pings INTEGER NOT NULL DEFAULT 0,         -- aznapi jelzések = aznapi aktív készülékek
    month_first INTEGER NOT NULL DEFAULT 0,   -- a hónap első jelzései; havi összegük = havi aktív készülékek
    new_installs INTEGER NOT NULL DEFAULT 0,  -- új telepítések első jelzései
    PRIMARY KEY (day, platform, version, channel)
);
