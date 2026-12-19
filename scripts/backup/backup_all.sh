#!/system/bin/sh
BY=/dev/block/platform/mtk-msdc.0/11120000.msdc0/by-name
OUT=/storage/0AF4-908D/pen-backup
LOG=/storage/0AF4-908D/pen-backup/backup.log
mkdir -p "$OUT" 2>/dev/null
cd "$BY" || exit 1
: > "$LOG"
echo "START $(date)" >> "$LOG"
for p in boot recovery preloader_a preloader_b lk lk2 logo para seccfg secro proinfo frp protect1 protect2 nvram nvdata keystore oemkeystore metadata odmdtbo expdb flashinfo sdrpmb cache vendor system userdata; do
  [ -e "$p" ] || { echo "SKIP $p (missing)" >> "$LOG"; continue; }
  sz=$(blockdev --getsize64 "$p" 2>/dev/null)
  echo "=== $p  size=$sz ===" >> "$LOG"
  dd if="$p" of="$OUT/$p.img" bs=1048576 2>>"$LOG"
  echo "MD5 $(md5sum "$OUT/$p.img" | cut -d' ' -f1)  $p" >> "$LOG"
done
echo "DONE $(date)" >> "$LOG"