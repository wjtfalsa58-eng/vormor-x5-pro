#!/system/bin/sh
DIR=/mnt/media_rw/9016-4EF8/_captest
EXPECT=d229adc02c7cd6da60ce18e5d954643b
ok=0
i=1
while [ $i -le 95 ]; do
  cp "$DIR/base.bin" "$DIR/t$i.bin" 2>/dev/null
  h=$(md5sum "$DIR/t$i.bin" 2>/dev/null | cut -d' ' -f1)
  if [ "$h" != "$EXPECT" ]; then
    echo "FAIL file=$i written_MB=$((ok*256)) hash=$h"
    exit 1
  fi
  ok=$((ok+1))
  echo "OK file=$i total_MB=$((ok*256))"
  i=$((i+1))
done
echo "PASS_ALL_MB=$((ok*256))"