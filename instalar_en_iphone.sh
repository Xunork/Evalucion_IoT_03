#!/usr/bin/env bash
set -e

export PATH="$HOME/.local/bin:$PATH"

echo "=========================================================="
echo " 🍎 Temporaptor - Herramienta de Conexión e Instalación iOS"
echo "    (libimobiledevice + ideviceinstaller + AltServer-Linux)"
echo "=========================================================="
echo ""

echo "[1/3] Buscando iPhone conectado por USB..."
UDID=$(idevice_id -l 2>/dev/null | head -n 1 || true)

if [ -z "$UDID" ]; then
    echo "❌ No se detectó ningún iPhone conectado por cable USB."
    echo ""
    echo "Pasos para conectar tu iPhone:"
    echo "  1. Conecta el iPhone a tu PC con Linux usando el cable USB."
    echo "  2. Desbloquea la pantalla del iPhone."
    echo "  3. Si aparece '¿Confiar en esta computadora?' en el iPhone, toca 'Confiar' e ingresa tu código."
    echo "  4. Vuelve a ejecutar este script: ./instalar_en_iphone.sh"
    exit 1
fi

echo "✅ iPhone detectado con UDID: $UDID"

echo ""
echo "[2/3] Verificando emparejamiento (Lockdown Pairing) con el iPhone..."
if ! idevicepair validate >/dev/null 2>&1; then
    echo "🔒 Emparejando iPhone... (Desbloquea tu iPhone y toca 'Confiar' en la pantalla si aparece)"
    idevicepair pair
fi

DEVICE_NAME=$(ideviceinfo -k DeviceName 2>/dev/null || echo "iPhone")
IOS_VERSION=$(ideviceinfo -k ProductVersion 2>/dev/null || echo "iOS")
echo "✅ Conectado exitosamente a: $DEVICE_NAME (iOS $IOS_VERSION)"

echo ""
echo "[3/3] Preparando instalación de aplicación..."
IPA_FILE="${1:-Temporaptor.ipa}"

if [ ! -f "$IPA_FILE" ]; then
    echo "ℹ️  No se encontró el archivo '$IPA_FILE' en la carpeta actual."
    echo ""
    echo "Opciones disponibles:"
    echo "  A) Para instalar un archivo .ipa firmado con tu Apple ID gratuito (AltServer):"
    echo "     AltServer -u $UDID -a tu_correo_apple@icloud.com -p 'tu_contraseña_apple' archivo.ipa"
    echo ""
    echo "  B) Para instalar un archivo .ipa directamente con ideviceinstaller:"
    echo "     ideviceinstaller -u $UDID -i archivo.ipa"
    echo ""
    echo "  C) Para listar las apps instaladas actualmente en tu iPhone:"
    echo "     ideviceinstaller -u $UDID -l"
    exit 0
fi

echo "📦 Instalando $IPA_FILE en $DEVICE_NAME ($UDID)..."
if [ -n "$APPLE_ID" ] && [ -n "$APPLE_PASSWORD" ]; then
    echo "🔐 Firmando e instalando con AltServer usando Apple ID ($APPLE_ID)..."
    AltServer -u "$UDID" -a "$APPLE_ID" -p "$APPLE_PASSWORD" "$IPA_FILE"
else
    echo "📲 Instalando con ideviceinstaller..."
    ideviceinstaller -u "$UDID" -i "$IPA_FILE" || {
        echo ""
        echo "⚠️  Nota: En iPhones sin Jailbreak, Apple exige firmar el .ipa con tu Apple ID."
        echo "   Ejecuta:"
        echo "   AltServer -u $UDID -a tu_apple_id@gmail.com -p 'tu_password' $IPA_FILE"
    }
fi
