#!/system/bin/sh
# BT 缓存重定向到 SD 卡（自动识别当前插入的卷）
DST=/storage/emulated/0/Android/data/com.chinasoul.bt/files/Movies
CARD=""
i=0
while [ $i -lt 60 ]; do
  for d in /storage/*-*; do
    case "$d" in *emulated*|*self*|*sdcard0*) continue;; esac
    [ -d "$d/Android" ] && CARD="$d" && break
  done
  [ -n "$CARD" ] && break
  sleep 2
  i=$((i+1))
done
[ -z "$CARD" ] && exit 0
SRC="$CARD/Android/data/com.chinasoul.bt/files/Movies"
mkdir -p "$SRC" 2>/dev/null
if ! mount | grep -q " $DST "; then
  mount --bind "$SRC" "$DST" 2>/dev/null
fi