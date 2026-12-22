"""앱 지표값과 TA-Lib(트레이딩뷰와 같은 정의) 기준값 비교.
사용: python3 compare_talib.py <봉.csv> <앱결과.csv> [이름]
- 봉.csv: ts,open,high,low,close,volume
- 앱결과.csv: IndicatorCheck dump 결과
트레이딩뷰 정의: SMA, EMA(첫 값=SMA), RSI(와일더 RMA), MACD=EMA12-EMA26·시그널 EMA9,
볼린저(모집단 표준편차), 스토캐스틱 Slow(14,3,3, SMA). TA-Lib 의 같은 함수로 기준값을 만든다.
(TA-Lib MACD 함수는 빠른 EMA 시작점이 트레이딩뷰와 달라 EMA 두 개로 직접 만든다)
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
scale = {"rsi14": 1.0, "stoch_k": 1.0, "stoch_d": 1.0}  # 0~100 지표는 점(포인트) 오차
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
