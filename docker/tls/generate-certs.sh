#!/bin/sh
# Creates a local certificate authority and a certificate for the gateway.
set -eu

DAYS=365
OUT_DIR="$(cd "$(dirname "$0")" && pwd)/certs"

mkdir -p "$OUT_DIR"
cd "$OUT_DIR"

# Certificate authority: clients trust this once.
openssl req -x509 -newkey rsa:4096 -nodes -keyout ca.key -out ca.crt \
  -days "$DAYS" -subj "/CN=Tabkeeper Local CA"

# Gateway key and signing request.
openssl req -newkey rsa:2048 -nodes -keyout gateway.key -out gateway.csr \
  -subj "/CN=localhost"

# Gateway certificate, signed by the authority, valid for these names.
printf 'subjectAltName=DNS:localhost,IP:127.0.0.1\nbasicConstraints=CA:FALSE\nextendedKeyUsage=serverAuth\n' > gateway.ext
openssl x509 -req -in gateway.csr -CA ca.crt -CAkey ca.key -CAcreateserial \
  -out gateway.crt -days "$DAYS" -extfile gateway.ext

rm -f gateway.csr gateway.ext ca.srl
chmod 600 ca.key gateway.key
echo "Created ca.crt, ca.key, gateway.crt, gateway.key in $OUT_DIR"