#!/system/bin/sh
DST=/storage/emulated/0/Android/data/com.chinasoul.bt/files/Movies
mount | grep -q " $DST " && umount "$DST"
umount /mnt/bt-sd 2>/dev/null
mount -o remount,rw,uid=1023,gid=1023,fmask=0000,dmask=0000 /mnt/media_rw/0AF4-908D 2>&1
echo "--- remount 后 ---"
mount | grep media_rw | head -2
ls -ld /mnt/media_rw/0AF4-908D /mnt/media_rw/0AF4-908D/BT-offline 2>&1
mount --bind /mnt/media_rw/0AF4-908D/BT-offline "$DST" 2>&1
echo "--- 应用视角 ---"
ls -ld "$DST"
cat > /data/local/tmp/w3.sh <<EOF
echo hello > $DST/_app_test.txt && cat $DST/_app_test.txt
EOF
chmod 755 /data/local/tmp/w3.sh
su 10061 -c "sh /data/local/tmp/w3.sh" 2>&1
echo "--- 结果 ---"
ls -l /mnt/media_rw/0AF4-908D/BT-offline/_app_test.txt 2>&1
rm -f "$DST/_app_test.txt" 2>/dev/null
echo DONE