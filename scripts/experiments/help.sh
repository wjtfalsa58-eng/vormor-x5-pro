cd /data/data/com.qwenpen/files
./llama-cli --help 2>&1 | grep -iE 'jinja|chat-template|reason|think|--sys' | head -15