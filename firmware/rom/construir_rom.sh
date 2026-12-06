#!/usr/bin/env bash
# Construye el rom.zip de Liquid Y1 para el Actualizador (Updater CE).
#
#   construir_rom.sh <rom-base.zip> <LiquidY1.apk> <salida.zip>
#
# Toma un ROM del Y1 (Better-Y o el original, con su scatter y sus imágenes),
# mete Liquid Y1 en /system/app de system.img y vuelve a empaquetarlo igual.
# Instalado en /system/app, Android 4.2 respeta la prioridad del filtro HOME de
# Liquid y arranca en él sin preguntar. Como el ROM lleva userdata.img, flashearlo
# es una instalación limpia: la primera vez sale el recorrido de bienvenida.
#
# Solo Linux: usa debugfs (e2fsprogs) para escribir en la imagen ext4 sin montarla,
# y simg2img (android-sdk-libsparse-utils) si la imagen viene en formato sparse.
set -euo pipefail

if [ $# -ne 3 ]; then
    echo "uso: $0 <rom-base.zip> <LiquidY1.apk> <salida.zip>" >&2
    exit 2
fi
base=$(realpath "$1")
apk=$(realpath "$2")
out=$(realpath -m "$3")

for tool in unzip zip debugfs e2fsck; do
    command -v "$tool" >/dev/null || { echo "falta $tool (sudo apt-get install e2fsprogs zip unzip)" >&2; exit 1; }
done

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
unzip -q "$base" -d "$work/rom"

scatter=$(find "$work/rom" -name '*_Android_scatter.txt' | head -n 1)
[ -n "$scatter" ] || { echo "el ROM base no tiene archivo scatter" >&2; exit 1; }
dir=$(dirname "$scatter")
sys="$dir/system.img"
[ -f "$sys" ] || { echo "el ROM base no tiene system.img junto al scatter" >&2; exit 1; }

# Instalación limpia: el ROM tiene que borrar los datos del usuario.
if [ ! -f "$dir/userdata.img" ]; then
    echo "aviso: el ROM base no trae userdata.img; el Actualizador debe borrar los datos (do_not_keep_data)" >&2
fi

# Imagen sparse (magia 0xED26FF3A): se pasa a ext4 normal.
if [ "$(od -An -tx1 -N4 "$sys" | tr -d ' \n')" = "3aff26ed" ]; then
    command -v simg2img >/dev/null || { echo "system.img es sparse: instala android-sdk-libsparse-utils" >&2; exit 1; }
    simg2img "$sys" "$sys.raw"
    mv "$sys.raw" "$sys"
fi

# Liquid Y1 en /app (la partición se monta en /system), del root y legible por todos.
cat > "$work/debugfs.txt" <<EOF
cd /app
rm LiquidY1.apk
write $apk LiquidY1.apk
set_inode_field LiquidY1.apk mode 0100644
set_inode_field LiquidY1.apk uid 0
set_inode_field LiquidY1.apk gid 0
EOF
# «rm» falla si no existía; debugfs sigue con el resto.
debugfs -w -f "$work/debugfs.txt" "$sys" >/dev/null 2>"$work/debugfs.log" || true

# Comprobación: el archivo está, mide lo mismo que el APK y el sistema de archivos está sano.
size=$(debugfs -R "stat /app/LiquidY1.apk" "$sys" 2>/dev/null | sed -n 's/.*Size: \([0-9]*\).*/\1/p' | head -n 1)
want=$(stat -c %s "$apk")
if [ "$size" != "$want" ]; then
    cat "$work/debugfs.log" >&2
    echo "no se pudo escribir /system/app/LiquidY1.apk (tamaño ${size:-0}, esperado $want)" >&2
    exit 1
fi
e2fsck -fn "$sys" >/dev/null || { echo "e2fsck encuentra errores en system.img" >&2; exit 1; }

# Mismo contenido y misma estructura que el ROM base, con system.img nuevo.
mkdir -p "$(dirname "$out")"
rm -f "$out"
(cd "$work/rom" && zip -q -r -X "$out" .)
echo "listo: $out ($(du -h "$out" | cut -f1))"
