#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
for d in relay relay-gmx; do
    for f in "$d"/*.sh; do bash -n "$f"; done
    for t in transport recipients; do
        grep -Fq 'testempfaenger@example\.org' "$d/$t.pcre"
    done
done
grep -Fq 'projektkonto@example.org' relay-gmx/generic.pcre
echo "OK: Shellsyntax und Platzhalter der Vorlagen"
