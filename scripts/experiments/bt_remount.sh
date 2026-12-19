#!/system/bin/sh
SRC=/storage/0AF4-908D/BT-offline
DST_OLD=/data/media/0/Android/data/com.chinasoul.bt/files/Movies
DST=/storage/emulated/0/Android/data/com.chinasoul.bt/files/Movies
umount "$DST_OLD" 2>/dev/null
umount "$DST" 2>/dev/null
mkdir -p "$SRC" "$DST"
mount --bind "$SRC" "$DST"
echo "--- mount ---"
mount | grep chinasoul
echo "--- 应用视角 ls ---"
ls -la "$DST"
echo "--- 以 BT 身份(10061)写入 ---"
cat > /data/local/tmp/wtest.sh <<EOF
echo appwrite > $DST/_app_test.txt
EOF
chmod 755 /data/local/tmp/wtest.sh
su 10061 -c "sh /data/local/tmp/wtest.sh" 2>&1
echo "--- 写入结果 ---"
ls -l "$DST/_app_test.txt" 2>&1
ls -l "$SRC/_app_test.txt" 2>&1
rm -f "$DST/_app_test.txt" 2>/dev/null
echo DONE