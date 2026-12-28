#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
sudo docker compose --env-file images.env exec -T prometheus wget -qO- http://localhost:9090/api/v1/rules | python3 -c '
import json,sys
rules=[r for g in json.load(sys.stdin)["data"]["groups"] if g["name"]=="gruppe10-test" for r in g["rules"]]
print("Geladen:",len(rules),"OK:",sum(r["health"]=="ok" for r in rules))
for r in rules:
 if r["health"]!="ok" or r["state"]!="inactive": print(r["name"],r["state"],r.get("lastError",""),[a["labels"].get("typ","") for a in r.get("alerts",[])])
'
