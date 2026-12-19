#!/system/bin/sh
DIR=/mnt/media_rw/9016-4EF8/_captest
EXPECT=d229adc02c7cd6da60ce18e5d954643b
rm -f "$DIR/t82.bin" 2>/dev/null
getfree() {
  df -k "$1" 2>/dev/null | tail -1 | tr -s ' ' | cut -d' ' -f4
}
ok=81
i=82
while [ $i -le 130 ]; do
  FREE=$(getfree "$DIR")
  [ -z "$FREE" ] && FREE=0
  if [ "$FREE" -lt 300000 ]; then
    echo "FILLED_OK total_files=$ok free_MB=$((FREE/1024))"
    exit 0
  fi
  cp "$DIR/base.bin" "$DIR/t$i.bin" 2>/dev/null
  h=$(md5sum "$DIR/t$i.bin" 2>/dev/null | cut -d' ' -f1)
  if [ "$h" != "$EXPECT" ]; then
    FREE2=$(getfree "$DIR"); [ -z "$FREE2" ] && FREE2=0
    if [ "$FREE2" -lt 300000 ]; then echo "FILLED_OK total_files=$ok free_MB=$((FREE2/1024))"; exit 0; fi
    echo "FAIL file=$i written_MB=$((ok*256)) hash=$h free_MB=$((FREE2/1024))"
    exit 1
  fi
  ok=$((ok+1))
  echo "OK file=$i total_MB=$((ok*256))"
  i=$((i+1))
done
echo "PASS_ALL_MB=$((ok*256))"