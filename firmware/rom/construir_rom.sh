#!/usr/bin/env bash
# Construye el ROM de Liquid Y1 para el Actualizador (Updater CE).
#
#   construir_rom.sh <rom-base.zip> <LiquidY1.apk> <salida.zip> [versión] [Type A|Type B]
#
# Toma un ROM del Y1 (Better-Y o el original, con su scatter y sus imágenes),
# mete Liquid Y1 en /system/app de system.img y vuelve a empaquetarlo igual.
# Instalado en /system/app, Android 4.2 respeta la prioridad del filtro HOME de
# Liquid y arranca en él sin preguntar. Como el ROM lleva userdata.img, flashearlo
# es una instalación limpia: la primera vez sale el recorrido de bienvenida.
#
# Lo que pide el Actualizador para instalar sin sorpresas (innioasis.app/developers.html):
# - system.img, userdata.img y cache.img en ext4 normal, no sparse (MTKclient en macOS
#   y Linux no acepta sparse).
# - Todas las imágenes que nombra el scatter, sin faltar ninguna.
# - fw_package.ini y updater.png junto al scatter: nombre, versión e icono del paquete.
# - Zip plano con Deflate al máximo.
#
# Solo Linux: usa debugfs (e2fsprogs) para escribir en la imagen ext4 sin montarla,
# y simg2img (android-sdk-libsparse-utils) si alguna imagen viene en formato sparse.
set -euo pipefail

if [ $# -lt 3 ] || [ $# -gt 5 ]; then
    echo "uso: $0 <rom-base.zip> <LiquidY1.apk> <salida.zip> [versión] [Type A|Type B]" >&2
    exit 2
fi
base=$(realpath "$1")
apk=$(realpath "$2")
out=$(realpath -m "$3")
version=${4:-dev}
tipo=${5:-Type A}
here=$(dirname "$(realpath "$0")")

for tool in unzip zip debugfs e2fsck sha256sum; do
    command -v "$tool" >/dev/null || { echo "falta $tool (sudo apt-get install e2fsprogs zip unzip)" >&2; exit 1; }
done

# El APK tiene que ser un zip sano: un APK truncado se instala en /system/app y Android
# lo ignora en silencio, y el Y1 arrancaría sin launcher.
unzip -tq "$apk" >/dev/null || { echo "el APK está dañado: $apk" >&2; exit 1; }

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
echo "base: $(basename "$base") sha256 $(sha256sum "$base" | cut -d' ' -f1)"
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

# Imágenes sparse (magia 0xED26FF3A): se pasan a ext4 normal, que es lo que esperan
# SP Flash Tool y MTKclient en los tres sistemas.
for img in system.img userdata.img cache.img; do
    f="$dir/$img"
    [ -f "$f" ] || continue
    if [ "$(od -An -tx1 -N4 "$f" | tr -d ' \n')" = "3aff26ed" ]; then
        command -v simg2img >/dev/null || { echo "$img es sparse: instala android-sdk-libsparse-utils" >&2; exit 1; }
        simg2img "$f" "$f.raw"
        mv "$f.raw" "$f"
        echo "$img: sparse -> ext4"
    fi
done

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

# Comprobación: el archivo está, mide lo mismo que el APK y los sistemas de archivos están sanos.
size=$(debugfs -R "stat /app/LiquidY1.apk" "$sys" 2>/dev/null | sed -n 's/.*Size: \([0-9]*\).*/\1/p' | head -n 1)
want=$(stat -c %s "$apk")
if [ "$size" != "$want" ]; then
    cat "$work/debugfs.log" >&2
    echo "no se pudo escribir /system/app/LiquidY1.apk (tamaño ${size:-0}, esperado $want)" >&2
    exit 1
fi
for img in system.img userdata.img cache.img; do
    [ -f "$dir/$img" ] || continue
    e2fsck -fn "$dir/$img" >/dev/null || { echo "e2fsck encuentra errores en $img" >&2; exit 1; }
done

# Todas las imágenes que nombra el scatter tienen que estar: si falta una, el Actualizador
# no da por terminada la extracción y no deja instalar.
missing=0
while read -r name; do
    if [ -z "$name" ] || [ "$name" = "NONE" ]; then continue; fi
    [ -f "$dir/$name" ] || { echo "falta $name (lo pide el scatter)" >&2; missing=1; }
done < <(sed -n 's/^[[:space:]]*file_name:[[:space:]]*\([^[:space:]]*\).*/\1/p' "$scatter" | sort -u)
[ "$missing" = 0 ] || exit 1

# Nombre, versión e icono que muestra el Actualizador.
cat > "$dir/fw_package.ini" <<EOF
[fw_package]
name = Liquid Y1
version = $version
model = Y1
type = $tipo
description = Liquid Glass launcher for the Y1. Clean install: settings and apps on the player are erased; the microSD card is left alone.
do_not_keep_data = true
EOF
if [ -f "$here/updater.png" ]; then cp "$here/updater.png" "$dir/updater.png"; fi

# Mismo contenido y misma estructura que el ROM base, con system.img nuevo.
mkdir -p "$(dirname "$out")"
rm -f "$out"
(cd "$work/rom" && zip -q -9 -r -X "$out" .)
unzip -tq "$out" >/dev/null || { echo "el zip resultante está dañado" >&2; exit 1; }
echo "listo: $out ($(stat -c %s "$out") bytes, sha256 $(sha256sum "$out" | cut -d' ' -f1))"
