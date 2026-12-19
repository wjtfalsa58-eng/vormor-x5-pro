#!/system/bin/sh
# 密码页守护：开机启动服务，并定时检查/自愈
sleep 20
am start-foreground-service -n com.qwenpen.gate/.GateService >/dev/null 2>&1
cmd package set-home-activity com.qwenpen.gate/.GateActivity >/dev/null 2>&1
while true; do
  sleep 30
  n=$(dumpsys activity services com.qwenpen.gate 2>/dev/null | grep -c "GateService")
  if [ "$n" -eq 0 ]; then
    am start-foreground-service -n com.qwenpen.gate/.GateService >/dev/null 2>&1
  fi
done