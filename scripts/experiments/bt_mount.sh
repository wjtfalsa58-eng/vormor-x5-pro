su -c '
SRC=/storage/0AF4-908D/BT-offline
DST=/data/media/0/Android/data/com.chinasoul.bt/files/Movies
mkdir -p "$SRC"
mkdir -p "$DST"
# 把现有内容搬到 SD
cp -a "$DST"/. "$SRC"/ 2>/dev/null
rm -rf "$DST"/* 2>/dev/null
# 绑定挂载
mount --bind "$SRC" "$DST"
echo "--- 挂载结果 ---"
mount | grep -i BT-offline
echo "--- 测试写入 ---"
echo test > "$DST/_mount_test.txt" 2>&1
ls -l "$DST/_mount_test.txt" 2>&1
ls -l "$SRC/_mount_test.txt" 2>&1
rm -f "$DST/_mount_test.txt"
echo DONE
'