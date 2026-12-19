#!/system/bin/sh
PRIMARY=/storage/emulated/0/Android/data/com.chinasoul.bt/files/Movies
SDPATH=/storage/0AF4-908D/Android/data/com.chinasoul.bt/files/Movies
# 清掉之前的错误挂载
mount | grep -q " $PRIMARY " && umount "$PRIMARY"
mount | grep -q " $SDPATH " && umount "$SDPATH"
mkdir -p "$SDPATH"
# 把 SD 上的 BT-offline 内容迁移到新路径
if [ -d /storage/0AF4-908D/BT-offline ]; then
  cp -a /storage/0AF4-908D/BT-offline/. "$SDPATH"/ 2>/dev/null
fi
echo "--- 源目录权限 ---"
ls -ld "$SDPATH"
mount --bind "$SDPATH" "$PRIMARY" 2>&1
echo "--- 挂载结果 ---"
mount | grep chinasoul
echo "--- 以 BT(10061) 身份写入测试 ---"
cat > /data/local/tmp/w5.sh <<EOF
mkdir -p $PRIMARY/offline/subtest 2>&1
echo hello > $PRIMARY/offline/subtest/_app_ok.txt 2>&1
echo done
EOF
chmod 755 /data/local/tmp/w5.sh
su 10061 -c "sh /data/local/tmp/w5.sh" 2>&1
echo "--- 写入校验（SD 上应能看到）---"
ls -l "$SDPATH/offline/subtest/_app_ok.txt" 2>&1