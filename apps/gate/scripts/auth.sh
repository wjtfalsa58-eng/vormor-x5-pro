#!/system/bin/sh
echo "--- 当前策略 ---"
magisk --sqlite "select uid,policy from policies" 2>&1 | head -10
echo "--- 授权 UID 10065 ---"
magisk --sqlite "insert or replace into policies (uid,policy,until,logging,notification) values (10065,2,0,1,1)" 2>&1
magisk --sqlite "select uid,policy from policies" 2>&1 | grep 10065