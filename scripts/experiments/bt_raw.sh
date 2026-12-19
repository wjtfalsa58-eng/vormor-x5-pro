#!/system/bin/sh
DEV=/dev/block/vold/public:179,129
SRC=/storage/0AF4-908D/BT-offline
DST=/storage/emulated/0/Android/data/com.chinasoul.bt/files/Movies
mount | grep -q " $DST " && umount "$DST"
mkdir -p /mnt/bt-sd
umount /mnt/bt-sd 2>/dev/null
mount -t vfat -o rw,uid=10061,gid=1015,fmask=0000,dmask=0000,utf8 "$DEV" /mnt/bt-sd 2>&1
echo "--- 原始挂载 ---"
mount | grep bt-sd
mkdir -p /mnt/bt-sd/BT-offline
mount --bind /mnt/bt-sd/BT-offline "$DST" 2>&1
echo "--- 绑定后 ---"
mount | grep chinasoul
ls -la "$DST" | head -5
echo "--- 以 BT 身份写入 ---"
cat > /data/local/tmp/w2.sh <<EOF
echo hello > $DST/_app_test.txt
cat $DST/_app_test.txt
EOF
su 10061 -c "sh /data/local/tmp/w2.sh" 2>&1
echo "--- 校验 ---"
ls -l "$DST/_app_test.txt" 2>&1
ls -l /mnt/bt-sd/BT-offline/_app_test.txt 2>&1
rm -f "$DST/_app_test.txt"
echo DONE