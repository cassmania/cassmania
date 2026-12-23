"""앱 지표값과 TA-Lib(트레이딩뷰와 같은 정의) 기준값 비교.
사용: python3 compare_talib.py <봉.csv> <앱결과.csv> [이름]
- 봉.csv: ts,open,high,low,close,volume
- 앱결과.csv: IndicatorCheck dump 결과
트레이딩뷰 정의: SMA, EMA(첫 값=SMA), RSI(와일더 RMA), MACD=EMA12-EMA26·시그널 EMA9,
볼린저(모집단 표준편차), 스토캐스틱 Slow(14,3,3, SMA). TA-Lib 의 같은 함수로 기준값을 만든다.
(TA-Lib MACD 함수는 빠른 EMA 시작점이 트레이딩뷰와 달라 EMA 두 개로 직접 만든다)
슈퍼트렌드는 TA-Lib 에 없어 트레이딩뷰 ta.supertrend 공식을 아래에 그대로 옮겨 비교한다.
ADX·DI 는 첫 값을 만드는 방법이 TA-Lib 과 트레이딩뷰가 달라, 앞부분은 트레이딩뷰 ta.dmi 공식과,
충분히 지난 뒤(300봉~)는 TA-Lib 과도 비교한다.
"""
import sys
import numpy as np
import pandas as pd
import talib

candles = pd.read_csv(sys.argv[1])
app = pd.read_csv(sys.argv[2])
name = sys.argv[3] if len(sys.argv) > 3 else sys.argv[1]
assert len(candles) == len(app) and (candles.ts.values == app.ts.values).all()
h, l, c = (candles[k].astype(float).values for k in ("high", "low", "close"))

ema12, ema26 = talib.EMA(c, 12), talib.EMA(c, 26)
macd = ema12 - ema26
sig = np.full_like(macd, np.nan)
valid = ~np.isnan(macd)
sig[valid] = talib.EMA(macd[valid], 9)
up, mid, lo = talib.BBANDS(c, 20, 2, 2, matype=0)
k, d = talib.STOCH(h, l, c, fastk_period=14, slowk_period=3, slowk_matype=0, slowd_period=3, slowd_matype=0)
ref = {
    "ma7": talib.SMA(c, 7), "ma25": talib.SMA(c, 25), "ma99": talib.SMA(c, 99),
    "bb_up": up, "bb_mid": mid, "bb_low": lo,
    "rsi14": talib.RSI(c, 14),
    "macd": macd, "macd_sig": sig, "macd_hist": macd - sig,
    "stoch_k": k, "stoch_d": d,
}


def rma(x, n):
    """ta.rma: 첫 유효값부터 n개의 단순평균으로 시작"""
    out = np.full(len(x), np.nan)
    start = int(np.argmax(~np.isnan(x)))
    if start + n > len(x):
        return out
    out[start + n - 1] = x[start:start + n].mean()
    for i in range(start + n, len(x)):
        out[i] = out[i - 1] + (x[i] - out[i - 1]) / n
    return out


def pine_supertrend(h, l, c, factor=3.0, n=10):
    pc = np.r_[np.nan, c[:-1]]
    tr = np.fmax(h - l, np.fmax(np.abs(h - pc), np.abs(l - pc)))
    atr = rma(tr, n)
    src = (h + l) / 2
    st, direction = np.full(len(c), np.nan), np.full(len(c), np.nan)
    prev_lo = prev_up = 0.0          # nz(band[1])
    for i in range(len(c)):
        lo, up = src[i] - factor * atr[i], src[i] + factor * atr[i]
        if i > 0:
            lo = lo if (lo > prev_lo or c[i - 1] < prev_lo) else prev_lo
            up = up if (up < prev_up or c[i - 1] > prev_up) else prev_up
        if np.isnan(atr[i]):
            prev_lo = prev_up = 0.0
            continue
        if i == 0 or np.isnan(atr[i - 1]):
            d = 1
        elif st[i - 1] == prev_up:
            d = -1 if c[i] > up else 1
        else:
            d = 1 if c[i] < lo else -1
        direction[i], st[i] = -d, (lo if d == -1 else up)   # 앱은 1=상승, 트레이딩뷰는 -1=상승
        prev_lo, prev_up = lo, up
    return st, direction


def pine_dmi(h, l, c, n=14):
    up, down = np.r_[np.nan, np.diff(h)], np.r_[np.nan, -np.diff(l)]
    pdm = np.where(np.isnan(up), np.nan, np.where((up > down) & (up > 0), up, 0.0))
    mdm = np.where(np.isnan(down), np.nan, np.where((down > up) & (down > 0), down, 0.0))
    pc = np.r_[np.nan, c[:-1]]
    tr = np.maximum(h - l, np.maximum(np.abs(h - pc), np.abs(l - pc)))  # 첫 봉은 na
    t = rma(tr, n)
    p, m = 100 * rma(pdm, n) / t, 100 * rma(mdm, n) / t
    s = p + m
    return p, m, 100 * rma(np.abs(p - m) / np.where(s == 0, 1, s), n)


if "cci20" in app:
    st, st_dir = pine_supertrend(h, l, c)
    p, m, adx = pine_dmi(h, l, c)
    ref.update({"cci20": talib.CCI(h, l, c, 20), "supertrend": st, "supertrend_dir": st_dir,
                "plus_di": p, "minus_di": m, "adx14": adx})
    if len(c) > 400:
        late = np.arange(len(c)) >= 300
        for col, r in (("plus_di", talib.PLUS_DI(h, l, c, 14)), ("minus_di", talib.MINUS_DI(h, l, c, 14)), ("adx14", talib.ADX(h, l, c, 14))):
            app[col + "_talib300"] = np.where(late, app[col], np.nan)
            ref[col + "_talib300"] = np.where(late, r, np.nan)

scale = {k: 1.0 for k in ref if k.startswith(("rsi", "stoch", "cci", "supertrend_dir", "plus_di", "minus_di", "adx"))}  # 0~100 지표는 점(포인트) 오차
rows = []
worst = 0.0
for col, r in ref.items():
    a = app[col].astype(float).values
    both = ~np.isnan(a) & ~np.isnan(r)
    missing = int((~np.isnan(r) & np.isnan(a)).sum())   # 기준엔 값이 있는데 앱은 비움
    extra = int((np.isnan(r) & ~np.isnan(a)).sum())     # 기준엔 없는데 앱은 그림
    if both.sum() == 0:
        rows.append((col, 0, float("nan"), missing, extra)); continue
    if col in scale:
        err = np.abs(a[both] - r[both]).max()           # 포인트
    else:
        err = (np.abs(a[both] - r[both]) / np.maximum(np.abs(c[both]), 1e-12)).max() * 100  # 가격 대비 %
    worst = max(worst, err)
    rows.append((col, int(both.sum()), err, missing, extra))

print(f"### {name} ({len(c)}봉)")
print("| 지표 | 비교한 봉 | 최대 오차 | 앱이 비운 봉 | 앱만 그린 봉 |")
print("|---|---:|---:|---:|---:|")
for col, n, err, miss, ext in rows:
    unit = "점" if col in scale else "% (가격 대비)"
    print(f"| {col} | {n} | {err:.2e} {unit} | {miss} | {ext} |")
print()
sys.exit(0 if worst < 1e-6 else 1)
