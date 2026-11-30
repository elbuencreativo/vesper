#!/bin/bash
# Reinicia el Bluetooth de las TV (arregla el control remoto "fantasma").
# Uso: tools/restart_bluetooth.sh [teatro|habitacion|todas]   (por defecto: teatro)
case "${1:-teatro}" in
  todas) targets=(teatro habitacion) ;;
  teatro|habitacion) targets=("$1") ;;
  *) echo "Uso: $0 [teatro|habitacion|todas]"; exit 1 ;;
esac
for t in "${targets[@]}"; do
  if [ "$t" = teatro ]; then ip=192.168.1.32:5555; else ip=192.168.1.116:5555; fi
  echo "→ $t ($ip)"
  adb connect "$ip" >/dev/null 2>&1
  if adb -s "$ip" shell 'svc bluetooth disable; sleep 4; svc bluetooth enable; sleep 6; settings get global bluetooth_on' | tail -1 | grep -q 1; then
    echo "  Bluetooth reiniciado. Prueba el control."
  else
    echo "  No se pudo (¿TV apagada o sin depuración por red?)"
  fi
done
