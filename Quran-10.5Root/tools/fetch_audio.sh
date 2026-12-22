#!/usr/bin/env bash
# تحميل مصحف الشيخ محمود خليل الحصري (آية بآية) ثم ضغطه إلى Opus
# الناتج: app/src/main/assets/audio/SSSAAA.opus  (سورة 3 أرقام + آية 3 أرقام)
#
# مصدران بالتتابع: everyayah.com ثم cdn.islamic.network (أرقام الآيات المتصل 1..6236)
# متغيرات اختيارية:
#   RECITER   مجلد القارئ على everyayah  (الافتراضي Husary_128kbps)
#   CDN_BITRATE  جودة المصدر الثاني      (الافتراضي 128)
#   OUT_DIR   مجلد الإخراج               (الافتراضي app/src/main/assets/audio)
#   SURAHS    سور للاختبار مثل "1 112"   (الافتراضي كل السور)
#   JOBS      عدد العمليات المتوازية     (الافتراضي 8)
set -uo pipefail

echo "إصدار سكربت الصوت: 3 (مصدران: everyayah + cdn.islamic.network)"

RECITER="${RECITER:-Husary_128kbps}"
EVERYAYAH="${EVERYAYAH:-https://everyayah.com/data/${RECITER}}"
CDN="${CDN:-https://cdn.islamic.network/quran/audio/${CDN_BITRATE:-128}/ar.husary}"
OUT_DIR="${OUT_DIR:-app/src/main/assets/audio}"
JOBS="${JOBS:-8}"
PASSES="${PASSES:-5}"
UA="Mozilla/5.0 (X11; Linux x86_64)"
COUNTS=(7 286 200 176 120 165 206 75 129 109 123 111 43 52 99 128 111 110 98 135 112 78 118 64 77 227 93 88 69 60 34 30 73 54 45 83 182 88 75 85 54 53 89 59 37 35 38 29 18 45 60 49 62 55 78 96 29 22 24 13 14 11 11 18 12 12 30 52 52 44 28 28 20 56 40 31 50 40 46 42 29 19 36 25 22 17 19 26 30 20 15 21 11 8 8 19 5 8 8 11 11 8 3 9 5 4 7 3 6 3 5 4 5 6)

# مجموع الآيات قبل كل سورة (لتحويل السورة/الآية إلى رقم متصل)
PREFIX=(0); __sum=0
for __n in "${COUNTS[@]}"; do __sum=$((__sum + __n)); PREFIX+=("$__sum"); done

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
mkdir -p "$OUT_DIR"
: > "$TMP/list.txt"
: > "$TMP/failed.txt"
: > "$TMP/ffmpeg.log"

if [ -n "${SURAHS:-}" ]; then LIST="$SURAHS"; PARTIAL=1; else LIST="$(seq 1 114)"; PARTIAL=0; fi
EXPECTED=0
for s in $LIST; do
  n=${COUNTS[$((s-1))]}
  for a in $(seq 1 "$n"); do
    printf "%03d%03d %d\n" "$s" "$a" "$(( ${PREFIX[$((s-1))]} + a ))" >> "$TMP/list.txt"
    EXPECTED=$((EXPECTED+1))
  done
done

echo "الملفات المطلوبة: $EXPECTED"
if ! command -v ffmpeg >/dev/null 2>&1; then
  echo "::error::ffmpeg غير مثبت — لا يمكن تحويل الصوت"
  exit 1
fi
echo "ffmpeg: $(ffmpeg -version 2>/dev/null | head -1)"
echo "فحص الوصول للمصادر:"
for u in "$EVERYAYAH/001001.mp3" "$CDN/1.mp3"; do
  code=$(curl -s -o /dev/null -w '%{http_code}' -A "$UA" --connect-timeout 15 --max-time 40 "$u" || echo "000")
  echo "  [$code] $u"
done

convert_one() {
  local id="$1" g="$2"
  local out="$OUT_DIR/$id.opus" part="$OUT_DIR/$id.opus.part" mp3="$TMP/$id.mp3"
  [ -s "$out" ] && return 0
  local got=0
  for try in 1 2 3; do
    for src in "$EVERYAYAH/$id.mp3" "$CDN/$g.mp3"; do
      if curl -fsSL -A "$UA" --connect-timeout 20 --max-time 120 --retry 2 --retry-all-errors -o "$mp3" "$src" && [ -s "$mp3" ]; then
        got=1; break 2
      fi
      rm -f "$mp3"
    done
    sleep $((try * 2))
  done
  if [ "$got" -ne 1 ]; then echo "$id" >> "$TMP/failed.txt"; return 0; fi
  if ffmpeg -nostdin -loglevel error -y -i "$mp3" -c:a libopus -b:a 18k -ac 1 -ar 16000 -application voip -f ogg "$part" 2>>"$TMP/ffmpeg.log" && [ -s "$part" ]; then
    mv -f "$part" "$out"
  else
    echo "$id" >> "$TMP/failed.txt"
    rm -f "$part"
  fi
  rm -f "$mp3"
}
export -f convert_one
export OUT_DIR EVERYAYAH CDN TMP UA

find "$OUT_DIR" -name '*.part' -delete 2>/dev/null || true

missing_list() { while read -r id g; do [ -s "$OUT_DIR/$id.opus" ] || echo "$id $g"; done < "$TMP/list.txt"; }

for pass in $(seq 1 "$PASSES"); do
  missing_list > "$TMP/todo.txt"
  M=$(wc -l < "$TMP/todo.txt")
  [ "$M" -eq 0 ] && break
  echo "الجولة $pass/$PASSES: متبقٍ $M ملف"
  P=$JOBS; [ "$pass" -gt 1 ] && P=3
  xargs -a "$TMP/todo.txt" -P "$P" -n 2 bash -c 'convert_one "$0" "$1"'
done

DONE=$(find "$OUT_DIR" -name '*.opus' | wc -l)
echo "تم تحويل: $DONE / $EXPECTED"
du -sh "$OUT_DIR" 2>/dev/null | sed 's/^/الحجم: /'
if [ -s "$TMP/ffmpeg.log" ]; then echo "أخطاء ffmpeg (أول 5):"; head -5 "$TMP/ffmpeg.log"; fi
if [ -s "$TMP/failed.txt" ]; then
  echo "ملفات فشلت ($(wc -l < "$TMP/failed.txt"))، أمثلة:"; sort -u "$TMP/failed.txt" | head -10
fi
if [ "$PARTIAL" = "0" ] && [ "$DONE" -lt $((EXPECTED * 99 / 100)) ]; then
  echo "::error::عدد الملفات الصوتية ناقص ($DONE من $EXPECTED)"
  exit 1
fi
exit 0
