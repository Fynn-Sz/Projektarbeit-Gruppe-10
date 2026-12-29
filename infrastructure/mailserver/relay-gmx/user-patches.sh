#!/bin/bash
set -euo pipefail

echo "=== Gruppe 10 - Relay-Konfiguration laden ==="

test -s /run/secrets/relay_password
test -s /etc/gruppe10-relay/transport.pcre
test -s /etc/gruppe10-relay/generic.pcre
test -s /etc/gruppe10-relay/recipients.pcre
test -s /etc/gruppe10-relay/senders.pcre
test -s /etc/gruppe10-relay/login.pcre

bash /etc/gruppe10-relay/configure-relay.sh

echo "=== Relay-Konfiguration abgeschlossen ==="
