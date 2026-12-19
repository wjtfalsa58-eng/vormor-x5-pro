#!/system/bin/sh
BY=/dev/block/platform/mtk-msdc.0/11120000.msdc0/by-name
cd $BY || exit 1
total=0
for p in *; do
  sz=$(blockdev --getsize64 "$p" 2>/dev/null)
  [ -z "$sz" ] && sz=0
  mb=$(( sz / 1048576 ))
  echo "$p $sz $mb"
  total=$(( total + sz ))
done
echo "TOTAL_BYTES $total"
echo "TOTAL_MB $(( total / 1048576 ))"