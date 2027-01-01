#!/usr/bin/env bash
set -Eeuo pipefail
DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
KEYSTORE="$DIR/../debug.keystore"
ALIAS="androiddebugkey"
PASSWORD="android"

fail() {
    printf 'ERROR: %s\n' "$1" >&2
    exit 1
}

valid_key() {
    keytool -list -storetype JKS -keystore "$1" -storepass "$PASSWORD" -alias "$ALIAS" >/dev/null 2>&1
}

command -v keytool >/dev/null 2>&1 || fail "Missing required JDK tool: keytool."

if [[ -e "$KEYSTORE" || -L "$KEYSTORE" ]]; then
    [[ -f "$KEYSTORE" ]] || fail "Keystore path is not a regular file: $KEYSTORE"
    if [[ -s "$KEYSTORE" ]] && valid_key "$KEYSTORE"; then
        printf 'Valid LumaVeil debug keystore already exists: %s\n' "$KEYSTORE"
        exit 0
    fi
    printf 'Invalid or incomplete debug keystore; replacing it.\n' >&2
    rm -f -- "$KEYSTORE"
fi

umask 077
TEMP_KEYSTORE="$KEYSTORE.tmp.$$.$RANDOM"
trap 'rm -f -- "$TEMP_KEYSTORE"' EXIT
keytool -genkeypair -noprompt     -keystore "$TEMP_KEYSTORE"     -storetype JKS     -storepass "$PASSWORD"     -alias "$ALIAS"     -keypass "$PASSWORD"     -keyalg RSA     -keysize 2048     -validity 10000     -dname "CN=LumaVeil Debug,O=Topt Studio,C=US" >/dev/null

valid_key "$TEMP_KEYSTORE" || fail "Generated debug keystore failed validation."
chmod 600 "$TEMP_KEYSTORE"
mv -f -- "$TEMP_KEYSTORE" "$KEYSTORE"
trap - EXIT
printf 'Created and verified LumaVeil debug keystore.\nBuild with: bash build.sh\n'
