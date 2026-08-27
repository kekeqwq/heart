#!/system/bin/sh
# Heart — GPL-3.0-or-later. See LICENSE.
until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 2; done
sleep 8
n=0
until pm path io.github.kekeqwq.heart >/dev/null 2>&1; do
  n=$((n+1)); [ $n -gt 30 ] && break; sleep 2
done
sh /data/local/tmp/heart-inject.sh
