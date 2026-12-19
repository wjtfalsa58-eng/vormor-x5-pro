#!/system/bin/sh
DST=/storage/emulated/0/Android/data/com.chinasoul.bt/files/Movies
mount | grep -q " $DST " && umount "$DST"
SDDIR=/storage/0AF4-908D/Android/data/com.chinasoul.bt
mkdir -p "$SDDIR"
cat > /data/local/tmp/w4.sh <<EOF
echo test1 > /storage/0AF4-908D/Android/data/com.chinasoul.bt/t1.txt 2>&1
echo test2 > /storage/0AF4-908D/Android/data/com.chinasoul.bt/files/t2.txt 2>&1
ls -l /storage/0AF4-908D/Android/data/com.chinasoul.bt/ 2>&1
EOF
chmod 755 /data/local/tmp/w4.sh
echo "--- 以 BT(10061) 身份尝试 ---"
su 10061 -c "sh /data/local/tmp/w4.sh" 2>&1
echo "--- 结果 ---"
ls -l "$SDDIR" 2>&1