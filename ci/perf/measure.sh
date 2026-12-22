#!/usr/bin/env bash
# 에뮬레이터에서 고치기 전(base)과 고친 뒤(new) APK 를 번갈아 깔고 같은 순서로 잰다.
# 결과: $OUT/metrics_<판>_<회차>.txt, 스크린샷 $OUT/shots/
set -u
OUT=${OUT:-ci-out}; mkdir -p "$OUT/shots"
PKG=com.aistudio.coinchart.mxkpqz
ACT=$PKG/com.example.MainActivity
UI="python3 ci/perf/ui.py"
adb shell settings put global window_animation_scale 1
adb shell cmd uimode night yes   # 김기범님 폰과 같은 다크 화면

shot() { adb exec-out screencap -p > "$OUT/shots/$1.png"; }

cpu_ticks() { # 프로세스가 쓴 CPU 시간(틱)
  local pid; pid=$(adb shell pidof $PKG | tr -d '\r')
  [ -z "$pid" ] && { echo 0; return; }
  adb shell cat /proc/$pid/stat | awk '{print $14+$15}'
}

run_variant() {
  local v=$1
  local round=$2
  local f="$OUT/metrics_${v}_${round}.txt"
  adb uninstall $PKG >/dev/null 2>&1
  adb install -r "apk/$v.apk" >/dev/null || { echo "install failed $v" | tee "$f"; return; }
  : > "$f"
  # 1) 차가운 시작 5번
  for i in 1 2 3 4 5; do
    adb shell am force-stop $PKG; sleep 2
    adb shell am start -W -n $ACT | awk -v i=$i '/TotalTime/{print "cold_start_ms_"i, $2}' >> "$f"
    sleep 6
  done
  # 2) 첫 화면에 시세가 채워지기까지(앱을 새로 띄운 뒤 '시세 수신 중…' 이 사라질 때까지)
  adb shell am force-stop $PKG; sleep 2
  local t0; t0=$(date +%s%N)
  adb shell am start -n $ACT >/dev/null
  local ready=""
  for i in $(seq 1 60); do
    sleep 0.5
    if $UI has "실시간 시세" && ! $UI has "시세 수신 중"; then ready=$(( ($(date +%s%N) - t0) / 1000000 )); break; fi
  done
  echo "first_price_ms ${ready:-timeout}" >> "$f"
  sleep 20   # 실시간 연결이 붙고 체결이 쌓이게 둔다
  [ "$round" = 1 ] && shot "${v}_1_dashboard"
  # 3) 가만히 보고 있을 때 CPU (30초, 실시간 체결·호가가 계속 들어오는 상태)
  local a b; a=$(cpu_ticks); sleep 30; b=$(cpu_ticks)
  echo "idle_cpu_percent $(awk -v a=$a -v b=$b 'BEGIN{printf "%.1f", (b-a)/100/30*100}')" >> "$f"
  # 4) 화면을 위아래로 스크롤할 때 프레임
  adb shell dumpsys gfxinfo $PKG reset >/dev/null
  for i in $(seq 1 8); do adb shell input swipe 540 1900 540 700 300; sleep 0.4; adb shell input swipe 540 700 540 1900 300; sleep 0.4; done
  adb shell dumpsys gfxinfo $PKG > "$OUT/gfx_${v}_${round}.txt"
  awk '/Total frames rendered/{print "frames_total", $4} /Janky frames:/{print "frames_janky_percent", $4} /50th percentile/{print "frame_p50_ms", $3} /90th percentile/{print "frame_p90_ms", $3} /95th percentile/{print "frame_p95_ms", $3} /99th percentile/{print "frame_p99_ms", $3}' "$OUT/gfx_${v}_${round}.txt" | head -6 | sed 's/ms$//; s/(//; s/%)//' >> "$f"
  # 5) 메모리
  adb shell dumpsys meminfo $PKG | awk '/TOTAL PSS:/{print "memory_pss_kb", $3; exit} /^ *TOTAL /{print "memory_pss_kb", $2; exit}' >> "$f"
  # 6) 화면 사진(1회차만)
  if [ "$round" = 1 ]; then
    adb shell input swipe 540 1900 540 1100 400; sleep 1.5; shot "${v}_2_chart"
    adb shell input swipe 540 1900 540 900 400; sleep 1.5; shot "${v}_3_lower"
    adb shell input swipe 540 600 540 2000 300; adb shell input swipe 540 600 540 2000 300; sleep 1
    $UI tap "브리핑 룸" && { sleep 3; shot "${v}_4_briefing"; adb shell input swipe 540 1900 540 600 400; sleep 2; shot "${v}_5_briefing_backtest"; adb shell input keyevent 4; sleep 1.5; }
    $UI tap "4시간" && { sleep 4; shot "${v}_6_4h"; }
    $UI tap "Upbit" && { sleep 8; shot "${v}_7_upbit"; }
  fi
  echo "--- $v $round"; cat "$f"
}

for r in 1 2; do run_variant base $r; run_variant new $r; done
adb shell cmd uimode night no
