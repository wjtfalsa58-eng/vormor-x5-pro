cd /data/data/com.qwenpen/files
rm -f /data/local/tmp/run4.log
nohup ./llama-cli -m /storage/9016-4EF8/qwen3.5-0.8b-q4km.gguf -c 512 -b 64 -ub 64 -t 4 -n 512 -sys "你是一个乐于助人的中文助手，回答简洁准确。" -p "请介绍一下中国的四大发明，每个说明历史背景和影响" --no-display-prompt -rea off -lm none -st > /data/local/tmp/run4.log 2>&1 &