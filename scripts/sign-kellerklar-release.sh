#!/usr/bin/env bash
# Sign a trusted CI input. The certificate is public; credentials stay in local files.
set -euo pipefail
umask 077
if [[ $# != 5 ]]; then
  echo "Usage: $0 apksigner.jar signing-input.apk keystore.p12 passphrase.txt output.apk" >&2
  exit 2
fi
signer=$1; input=$2; key=$3; pass=$4; output=$5
expected='70e20d93ab9c99698e0732ac90a7ef5699fa4b729f8c990b63600e057d679762'
for f in "$signer" "$input" "$key" "$pass"; do
  [[ -f "$f" ]] || { echo "Missing input file" >&2; exit 2; }
done
[[ ! -e "$output" ]] || { echo "Output already exists" >&2; exit 2; }
tmp=$(mktemp -d "$(dirname "$output")/.kellerklar-sign.XXXXXXXX")
trap 'rm -rf "$tmp"' EXIT
java -jar "$signer" sign --ks "$key" --ks-key-alias kellerklar-release   --ks-pass "file:$pass" --v1-signing-enabled false --v2-signing-enabled true   --v3-signing-enabled true --v4-signing-enabled false --out "$tmp/signed.apk" "$input"
java -jar "$signer" verify --verbose --print-certs "$tmp/signed.apk" > "$tmp/verification.txt"
actual=$(awk -F ': ' '/^Signer #1 certificate SHA-256 digest:/ {print $2}' "$tmp/verification.txt")
[[ "$actual" == "$expected" ]] || { echo "Release certificate mismatch; output not published" >&2; exit 1; }
grep -q 'Verified using v2 scheme (APK Signature Scheme v2): true' "$tmp/verification.txt"
grep -q 'Verified using v3 scheme (APK Signature Scheme v3): true' "$tmp/verification.txt"
mv "$tmp/signed.apk" "$output"
echo "Verified release APK with pinned signing certificate: $output"
