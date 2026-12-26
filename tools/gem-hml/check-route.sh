#!/bin/bash
# Offline rule evaluation. Does not establish a tunnel.
set -eu
cd "$(dirname "$0")"
rules() {
  cloudflared tunnel --config orders-hml.yml ingress "$@"
}
rules validate
base=https://pix-hml.bigbangcraft.com.br
endpoint=/sandbox/gems/orders
rules rule "$base$endpoint?type=order&data.id=ORDTEST" | grep -F 'http://127.0.0.1:18763'
for url in "$base/historico" "$base/precos" "$base/webhooks/mercado-pago" "$base$endpoint/" "https://invalid.example$endpoint"; do
  rules rule "$url" | grep -F 'http_status:404'
done
