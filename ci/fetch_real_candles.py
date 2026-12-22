"""실제 거래소 봉을 받아 CSV(ts,open,high,low,close,volume)로 저장. 사용: python3 fetch_real_candles.py <폴더>"""
import csv, json, sys, time, urllib.request, datetime as dt
out = sys.argv[1]

def get(url):
    req = urllib.request.Request(url, headers={"User-Agent": "coinchart-ci", "Accept": "application/json"})
    for i in range(4):
        try:
            with urllib.request.urlopen(req, timeout=20) as r:
                return json.loads(r.read().decode())
        except Exception as e:  # noqa
            print("retry", url, e); time.sleep(2 + i * 2)
    raise SystemExit("fetch failed: " + url)

def save(name, rows):
    with open(f"{out}/{name}.csv", "w", newline="") as f:
        w = csv.writer(f); w.writerow(["ts", "open", "high", "low", "close", "volume"]); w.writerows(rows)
    print(name, len(rows))

for sym, tf in [("BTCUSDT", "1d"), ("BTCUSDT", "4h"), ("BTCUSDT", "1h"), ("ETHUSDT", "4h"), ("SOLUSDT", "1d"),
                ("BTCUSDT", "1w"), ("BTCUSDT", "1M"), ("BTCUSDT", "12h"), ("BTCUSDT", "8h")]:
    k = get(f"https://data-api.binance.vision/api/v3/klines?symbol={sym}&interval={tf}&limit=1000")
    save(f"binance_{sym}_{tf}", [[r[0], r[1], r[2], r[3], r[4], r[5]] for r in k])

def upbit(path, name, pages=1):
    rows, to = [], ""
    for _ in range(pages):
        arr = get(f"https://api.upbit.com/{path}&count=200{to}")
        if not arr: break
        for o in arr:
            t = dt.datetime.strptime(o["candle_date_time_utc"], "%Y-%m-%dT%H:%M:%S").replace(tzinfo=dt.timezone.utc)
            rows.append([int(t.timestamp() * 1000), o["opening_price"], o["high_price"], o["low_price"],
                         o["trade_price"], o["candle_acc_trade_volume"]])
        to = "&to=" + urllib.request.quote(min(r[0] for r in rows) and dt.datetime.fromtimestamp(min(r[0] for r in rows) / 1000, dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"))
        time.sleep(0.3)
    rows = sorted({r[0]: r for r in rows}.values())
    save(name, rows)

try:
    upbit("v1/candles/days?market=KRW-BTC", "upbit_KRW-BTC_1d", pages=3)
    upbit("v1/candles/minutes/240?market=KRW-BTC", "upbit_KRW-BTC_4h", pages=3)
    upbit("v1/candles/weeks?market=KRW-BTC", "upbit_KRW-BTC_1w", pages=1)
except SystemExit as e:
    print("upbit skipped:", e)
