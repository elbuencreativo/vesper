#!/bin/bash
# Reinicia el Bluetooth de las TV (arregla el control remoto "fantasma").
# Las encuentra por su nombre en la red, aunque la IP cambie.
# Uso: tools/restart_bluetooth.sh [teatro|habitacion|todas]   (por defecto: teatro)
export PATH="$PATH:/opt/homebrew/bin:/usr/local/bin:$HOME/Library/Android/sdk/platform-tools"
case "${1:-teatro}" in
  todas) targets=(teatro habitacion) ;;
  teatro|habitacion) targets=("$1") ;;
  *) echo "Uso: $0 [teatro|habitacion|todas]"; exit 1 ;;
esac

# Red local (los tres primeros números de la IP del Mac)
base=$(ipconfig getifaddr en0 || ipconfig getifaddr en1)
base=${base%.*}
[ -z "$base" ] && { echo "No encuentro la red wifi del Mac."; exit 1; }

echo "Buscando TVs en $base.x ..."
# Hasta 3 intentos: una TV dormida tarda unos segundos en abrir el puerto de depuración.
for try in 1 2 3; do
  hosts=$(for i in $(seq 1 254); do (nc -z -G 1 "$base.$i" 5555 2>/dev/null && echo "$base.$i") & done; wait)
  [ -n "$hosts" ] && break
  echo "  (intento $try sin respuesta, reintento...)"; sleep 3
done
for h in $hosts; do adb connect "$h:5555" >/dev/null 2>&1; done
sleep 2

for t in "${targets[@]}"; do
  [ "$t" = teatro ] && match="Teatro" || match="habitaci"
  found=""
  for h in $hosts; do
    name=$(adb -s "$h:5555" shell settings get global device_name 2>/dev/null | tr -d '\r')
    case "$name" in *$match*) found="$h:5555"; break ;; esac
  done
  if [ -z "$found" ]; then
    echo "→ $t: no la encuentro. Revisa que la TV esté ENCENDIDA (en espera no responde) y en el mismo wifi."
    [ -z "$hosts" ] && echo "  Ninguna TV respondió en $base.x: ¿el Mac está en el mismo wifi?"
    continue
  fi
  echo "→ $t ($found)"
  if adb -s "$found" shell 'svc bluetooth disable; sleep 4; svc bluetooth enable; sleep 6; settings get global bluetooth_on' | tail -1 | grep -q 1; then
    echo "  Bluetooth reiniciado. Prueba el control."
  else
    echo "  Falló el reinicio."
  fi
done
