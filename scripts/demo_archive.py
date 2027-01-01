"""Private, consistent read-only cloud archives. Never exports login tokens.

Run with the project's locked Python environment. Credentials stay in the local
ignored env file and are never written to the archive or printed.
"""
from __future__ import annotations

import argparse
import gzip
import hashlib
import json
import re
import shutil
import subprocess
import zipfile
from datetime import datetime, timezone
from pathlib import Path
from urllib.parse import urlsplit

import httpx

ROOT = Path(__file__).resolve().parents[1]
TABLES = (
    'users', 'trips', 'demand_groups', 'occurrences', 'agreements', 'transfers',
    'interests', 'interest_voice_notes', 'conversations', 'chat_messages',
    'contact_grants', 'conversation_locations', 'notices', 'audits', 'vouches',
    'posts', 'driver_favorites', 'driver_application_photos', 'alembic_version',
)


def cloud_reader(env_path: Path):
    lines = env_path.read_text(encoding='utf-8-sig').splitlines()
    raw = next(line.split('=', 1)[1].strip().strip('"\'') for line in lines if line.startswith('DATABASE_URL='))
    raw = raw.replace('postgresql+psycopg://', 'postgresql://', 1)
    host = urlsplit(raw).hostname
    if not host or not host.endswith('.neon.tech'):
        raise ValueError('Expected the existing project Neon database')

    def query(statement: str):
        with httpx.Client(timeout=150) as client:
            response = client.post('https://' + host + '/sql',
                headers={'Neon-Connection-String': raw}, json={'query': statement, 'params': []})
        if response.status_code != 200:
            raise RuntimeError(f'Read-only archive query failed: HTTP {response.status_code}')
        return response.json()['rows']

    return query


def capture(query):
    existing = {row['table_name'] for row in query(
        "SELECT table_name FROM information_schema.tables WHERE table_schema='public' AND table_type='BASE TABLE'")}
    if existing - {'tokens'} != set(TABLES):
        raise RuntimeError('Database table set changed; review the archive scope first')
    # All data and the ledger are read by ONE SQL statement / one MVCC snapshot.
    entries = []
    for table in TABLES:
        order = 'conversation_id,user_id' if table == 'conversation_locations' else 'version_num' if table == 'alembic_version' else 'id'
        entries.extend([f"'{table}'", f"(SELECT coalesce(jsonb_agg(to_jsonb(t) ORDER BY {order}), '[]'::jsonb) FROM {table} t)"])
    statement = """SELECT jsonb_build_object(
        'captured_at',current_timestamp,
        'tables',jsonb_build_object(%s),
        'columns',(SELECT jsonb_agg(jsonb_build_object('table',table_name,'column',column_name,'type',data_type,'nullable',is_nullable,'default',column_default) ORDER BY table_name,ordinal_position)
            FROM information_schema.columns WHERE table_schema='public' AND table_name<>'tokens'),
        'seat_ledger_mismatches',(SELECT count(*)::int FROM trips t WHERE reserved<>(SELECT coalesce(sum(people),0) FROM agreements a WHERE a.trip_id=t.id AND a.status IN ('confirmed','completed')))
        ) AS snapshot""" % ','.join(entries)
    result = query(statement)[0]['snapshot']
    if isinstance(result, str):
        result = json.loads(result)
    if result['seat_ledger_mismatches'] != 0:
        raise RuntimeError('Seat ledger mismatch: archive cannot be labelled as a demo baseline')
    return result


def demo_summary(snapshot):
    tables = snapshot['tables']
    orders = {row['id']: row for row in tables['agreements']}
    trips = {row['id']: row for row in tables['trips']}
    a, b, t = orders.get(42), orders.get(43), trips.get(10)
    ready = bool(a and b and t and a['trip_id'] == b['trip_id'] == 10
        and a['passenger_id'] == 1 and b['passenger_id'] == 18
        and a['status'] == 'pending' and b['status'] == 'confirmed'
        and t['reserved'] == 1 and t['capacity'] == 3)
    return {
        'same_trip_recording_ready': ready,
        'xiaoxie_order_42': a['status'] if a else None,
        'xiaomei_order_43': b['status'] if b else None,
        'trip_10_reserved': t['reserved'] if t else None,
        'pending_driver_applications': sum(u['driver_status'] == 'pending' for u in tables['users']),
        'pending_familiarity_requests': sum(v['status'] == 'pending' for v in tables['vouches']),
    }


def verify(folder: Path):
    manifest = json.loads((folder / 'manifest.json').read_text(encoding='utf-8'))
    compressed = (folder / 'database.json.gz').read_bytes()
    if hashlib.sha256(compressed).hexdigest() != manifest['database_sha256']:
        raise RuntimeError('Database archive checksum mismatch')
    snapshot = json.loads(gzip.decompress(compressed))
    if set(snapshot['tables']) != set(TABLES) or 'tokens' in snapshot['tables']:
        raise RuntimeError('Unexpected archive scope')
    if {key: len(value) for key, value in snapshot['tables'].items()} != manifest['table_counts']:
        raise RuntimeError('Archive counts mismatch')
    if snapshot['seat_ledger_mismatches'] != 0:
        raise RuntimeError('Archive seat ledger is inconsistent')
    if manifest.get('apk_sha256'):
        if hashlib.sha256((folder / 'app-devicecheck.apk').read_bytes()).hexdigest() != manifest['apk_sha256']:
            raise RuntimeError('APK checksum mismatch')
    return manifest


def save(args):
    if not re.fullmatch(r'[a-z0-9-]{1,40}', args.label):
        raise ValueError('Use a short lowercase archive label')
    snapshot = capture(cloud_reader(args.database_env.resolve()))
    folder = args.output.resolve() / (datetime.now(timezone.utc).strftime('%Y%m%d-%H%M%S') + '-' + args.label)
    folder.mkdir(parents=True, exist_ok=False)
    compressed = gzip.compress(json.dumps(snapshot, ensure_ascii=False, separators=(',', ':')).encode('utf-8'), mtime=0)
    (folder / 'database.json.gz').write_bytes(compressed)
    manifest = {
        'format_version': 1, 'private': True, 'captured_at': snapshot['captured_at'],
        'source_commit': subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip(),
        'migration': [row['version_num'] for row in snapshot['tables']['alembic_version']],
        'table_counts': {key: len(value) for key, value in snapshot['tables'].items()},
        'excluded_tables': ['tokens'], 'contains_database_credentials': False,
        'database_sha256': hashlib.sha256(compressed).hexdigest(),
        'database_compressed_bytes': len(compressed), 'demo_summary': demo_summary(snapshot),
        'apk_sha256': None,
    }
    apk = ROOT / 'app/build/outputs/apk/deviceCheck/app-deviceCheck.apk'
    if apk.exists():
        shutil.copyfile(apk, folder / 'app-devicecheck.apk')
        manifest['apk_sha256'] = hashlib.sha256(apk.read_bytes()).hexdigest()
    (folder / 'manifest.json').write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding='utf-8')
    (folder / 'README.txt').write_text(
        '私有演示存档，请保留整个文件夹。不要提交到仓库或发给老师。\n'
        'database.json.gz 包含本应用业务数据和私有核查资料，不含登录令牌或数据库连接密钥。\n'
        'manifest.json 记录表数量、校验值和已核对的同车演示起点。\n'
        '附带APK仍连接当前共享云端，重新安装不会恢复数据。\n'
        '此存档只是备份，不会自动恢复、清空或修改云端。恢复前必须再存当前状态并核对恢复范围。\n'
        '在项目目录校验：.venv\\Scripts\\python.exe scripts\\demo_archive.py verify --archive "' + str(folder) + '"\n', encoding='utf-8')
    verify(folder)
    print(json.dumps({'archive': str(folder), 'verified': True, 'table_counts': manifest['table_counts'],
        'demo_summary': manifest['demo_summary'], 'excluded_tables': ['tokens'], 'cloud_modified': False}, ensure_ascii=True), flush=True)


def freeze(args):
    if not args.confirm_three_roles:
        raise ValueError('Freeze requires explicit confirmation of the three-role baseline')
    folder = args.archive.resolve()
    manifest = verify(folder)
    snapshot = json.loads(gzip.decompress((folder / 'database.json.gz').read_bytes()))
    users = {row['phone']: row for row in snapshot['tables']['users'] if row.get('account_owner_id') is None}
    expected = {'13800000001': 'passenger', '13800000003': 'driver', '13800000009': 'admin'}
    if any(users.get(phone, {}).get('role') != role for phone, role in expected.items()):
        raise RuntimeError('The expected three demo roles are not present')
    actors = {role: {'id': users[phone]['id'], 'name': users[phone]['name'], 'role': role} for phone, role in expected.items()}
    if not manifest['demo_summary']['same_trip_recording_ready']:
        raise RuntimeError('The confirmed same-trip baseline does not match')
    pointer = ROOT / '.runtime/demo-archives/FIXED_MASTER.json'
    if pointer.exists():
        raise RuntimeError('A fixed master already exists; never replace it automatically')
    package = folder.parent / ('fixed-master-' + folder.name + '.zip')
    with zipfile.ZipFile(package, 'x', compression=zipfile.ZIP_STORED) as archive:
        for name in ['database.json.gz', 'manifest.json', 'README.txt', 'app-devicecheck.apk']:
            item = folder / name
            if item.exists():
                archive.write(item, arcname=name)
    with zipfile.ZipFile(package) as archive:
        if archive.testzip() is not None:
            raise RuntimeError('Package integrity check failed')
    fixed = {
        'scope': 'passenger-driver-admin-full-demo', 'user_confirmed': True,
        'archive': str(folder), 'package': str(package),
        'package_sha256': hashlib.sha256(package.read_bytes()).hexdigest(),
        'database_sha256': manifest['database_sha256'], 'apk_sha256': manifest['apk_sha256'],
        'captured_at': manifest['captured_at'], 'source_commit': manifest['source_commit'],
        'demo_summary': manifest['demo_summary'], 'cloud_modified': False,
        'demo_actors': actors,
        'classroom_installation_isolation_implemented': False,
    }
    with pointer.open('x', encoding='utf-8') as file:
        json.dump(fixed, file, ensure_ascii=False, indent=2)
    print(json.dumps(fixed, ensure_ascii=True), flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest='command', required=True)
    create = sub.add_parser('save')
    create.add_argument('--database-env', type=Path, default=ROOT / '.runtime/neon.env')
    create.add_argument('--output', type=Path, default=ROOT / '.runtime/demo-archives')
    create.add_argument('--label', default='current')
    check = sub.add_parser('verify')
    check.add_argument('--archive', type=Path, required=True)
    fixed = sub.add_parser('freeze')
    fixed.add_argument('--archive', type=Path, required=True)
    fixed.add_argument('--confirm-three-roles', action='store_true')
    args = parser.parse_args()
    if args.command == 'save':
        save(args)
    elif args.command == 'freeze':
        freeze(args)
    else:
        manifest = verify(args.archive.resolve())
        print(json.dumps({'verified': True, 'archive': str(args.archive.resolve()), 'demo_summary': manifest['demo_summary']}, ensure_ascii=True), flush=True)


if __name__ == '__main__':
    main()
