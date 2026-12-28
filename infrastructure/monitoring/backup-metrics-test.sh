#!/bin/bash
set -euo pipefail
[[ $EUID == 0 && $(hostname) == maschinenverleih-test ]] || { echo "Nur als root auf maschinenverleih-test ausführen"; exit 1; }
out=/var/lib/node_exporter/textfile_collector
[[ -d $out ]]
bin=/usr/local/sbin/gruppe10-backup-metrics
unit=/etc/systemd/system/gruppe10-backup-metrics
install -m 0755 /dev/stdin "$bin" <<'PY'
#!/usr/bin/python3
import hashlib, os, re, tempfile, time
from pathlib import Path
base=Path('/var/backups/maschinenverleih')
out=Path('/var/lib/node_exporter/textfile_collector')
now=int(time.time())
rows={}
def collect(kind, filename, warn, crit):
    root=base/kind
    folders=sorted(p for p in root.iterdir() if not p.is_symlink() and p.is_dir()
                   and re.fullmatch(r'[0-9]{4}-[0-9]{2}-[0-9]{2}_[0-9]{6}-[A-Za-z0-9]{6}',p.name)) if root.is_dir() else []
    def emit(key,value):
        rows.setdefault(key,[]).append(f'gruppe10_backup_{key}{{typ="{kind}",environment="test"}} {value}')
    emit('directories',len(folders))
    ok=False
    status=2
    if folders:
        archive=folders[-1]/filename
        sums=folders[-1]/'SHA256SUMS'
        if archive.is_file() and not archive.is_symlink():
            size=archive.stat().st_size
            emit('latest_size_bytes',size)
            if sums.is_file() and not sums.is_symlink():
                stamp=int(sums.stat().st_mtime)
                emit('latest_timestamp_seconds',stamp)
                age=now-stamp
                digest=hashlib.sha256()
                with archive.open('rb') as f:
                    for part in iter(lambda:f.read(1048576),b''):
                        digest.update(part)
                ok=size>0 and sums.read_bytes()==f'{digest.hexdigest()}  {filename}\n'.encode()
                if ok and 0<=age<crit*60:
                    status=int(age>=warn*60)
    emit('checksum_ok',int(ok))
    emit('status',status)
collect('postgresql','maschinenverleih_test.dump',40,60)
collect('konfiguration','konfiguration.tar.gz',1500,1560)
with tempfile.NamedTemporaryFile(dir=out,mode='w',delete=False) as f:
    for key,lines in rows.items():
        print(f'# TYPE gruppe10_backup_{key} gauge',*lines,sep='\n',file=f)
    print(f'gruppe10_backup_check_timestamp_seconds{{environment="test"}} {now}',file=f)
os.chmod(f.name,0o644)
os.replace(f.name,out/'gruppe10_backup.prom')
PY
cat > "$unit.service" <<'UNIT'
[Unit]
Description=Gruppe 10 - Testsicherungen prüfen
ConditionHost=maschinenverleih-test
[Service]
Type=oneshot
ExecStart=/usr/bin/python3 -I /usr/local/sbin/gruppe10-backup-metrics
ProtectSystem=strict
ProtectHome=true
PrivateTmp=true
NoNewPrivileges=true
ReadWritePaths=/var/lib/node_exporter/textfile_collector
UNIT
cat > "$unit.timer" <<'UNIT'
[Unit]
Description=Gruppe 10 - Testsicherungen jede Minute prüfen
[Timer]
OnBootSec=1min
OnUnitActiveSec=1min
AccuracySec=1s
[Install]
WantedBy=timers.target
UNIT
systemctl daemon-reload
systemctl start gruppe10-backup-metrics.service
systemctl enable --now gruppe10-backup-metrics.timer
cat "$out/gruppe10_backup.prom"
