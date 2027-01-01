"""Restore an archive into a NEW EMPTY LOCAL test_* PostgreSQL database only.

This is an offline restore rehearsal, not a cloud reset command. Existing
databases are never emptied. Login tokens are never imported.
"""
from __future__ import annotations

import argparse
import gzip
import json
import os
import subprocess
import sys
from pathlib import Path

from sqlalchemy import LargeBinary, create_engine, func, select, text
from sqlalchemy.engine import make_url

from demo_archive import ROOT, TABLES, verify


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--archive', type=Path, required=True)
    parser.add_argument('--test-database-url', required=True)
    args = parser.parse_args()
    url = make_url(args.test_database_url)
    if (url.get_backend_name() != 'postgresql' or url.host not in ('127.0.0.1', 'localhost', '::1')
            or not (url.database or '').startswith('test_')):
        raise ValueError('Only a local PostgreSQL test_* database is allowed')
    folder = args.archive.resolve()
    verify(folder)
    snapshot = json.loads(gzip.decompress((folder / 'database.json.gz').read_bytes()))
    expected = {row['version_num'] for row in snapshot['tables']['alembic_version']}
    if len(expected) != 1:
        raise ValueError('Archive must contain exactly one reviewed schema revision')
    archived_revision = next(iter(expected))
    engine = create_engine(args.test_database_url)
    with engine.connect() as connection:
        count = connection.execute(text("SELECT count(*) FROM information_schema.tables WHERE table_schema='public' AND table_type='BASE TABLE'")).scalar_one()
        if count != 0:
            raise ValueError('Rehearsal requires a new empty database; nothing will be deleted')
    environment = {**os.environ, 'DATABASE_URL': args.test_database_url}
    # Import into its original schema first, then apply additive migrations.
    # This keeps the sealed master immutable when application code evolves.
    subprocess.run([sys.executable, '-m', 'alembic', 'upgrade', archived_revision], cwd=ROOT / 'backend', env=environment, check=True)
    os.environ['DATABASE_URL'] = args.test_database_url
    sys.path.insert(0, str(ROOT / 'backend'))
    from app.models import Base
    counts = {}
    with engine.begin() as connection:
        current = set(connection.execute(text('SELECT version_num FROM alembic_version')).scalars())
        if current != expected:
            raise ValueError('Archive schema differs from current source; review migrations first')
        tables = [table for table in Base.metadata.sorted_tables if table.name != 'tokens']
        if {table.name for table in tables} != set(TABLES) - {'alembic_version'}:
            raise ValueError('Mapped tables differ from archive scope')
        for table in tables:
            rows = []
            for original in snapshot['tables'][table.name]:
                row = dict(original)
                if set(row) - set(table.columns.keys()):
                    raise ValueError('Archive contains unknown columns')
                for column in table.columns:
                    value = row.get(column.name)
                    if value is not None and isinstance(column.type, LargeBinary):
                        if not isinstance(value, str) or not value.startswith('\\x'):
                            raise ValueError('Unexpected archived binary format')
                        row[column.name] = bytes.fromhex(value[2:])
                rows.append(row)
            if table.name == 'users':
                rows.sort(key=lambda row: (row.get('account_owner_id') is not None, row['id']))
            if rows:
                connection.execute(table.insert(), rows)
            counts[table.name] = connection.execute(select(func.count()).select_from(table)).scalar_one()
            if counts[table.name] != len(rows):
                raise RuntimeError('Restored table count mismatch')
            if 'id' in table.columns and table.c.id.primary_key:
                sequence = connection.execute(text("SELECT pg_get_serial_sequence(:table,'id')"), {'table': table.name}).scalar_one()
                last = connection.execute(select(func.max(table.c.id))).scalar_one()
                if sequence and last is not None:
                    connection.execute(text('SELECT setval(CAST(:sequence AS regclass),:last,true)'), {'sequence': sequence, 'last': last})
        ledger = connection.execute(text("SELECT count(*) FROM trips t WHERE reserved<>(SELECT coalesce(sum(people),0) FROM agreements a WHERE a.trip_id=t.id AND a.status IN ('confirmed','completed'))")).scalar_one()
        if ledger != 0:
            raise RuntimeError('Restored seat ledger mismatch')
        token_count = connection.execute(text('SELECT count(*) FROM tokens')).scalar_one()
        if token_count != 0:
            raise RuntimeError('Login sessions must not be restored')
    engine.dispose()
    subprocess.run([sys.executable, '-m', 'alembic', 'upgrade', 'head'], cwd=ROOT / 'backend', env=environment, check=True)
    print(json.dumps({'restored_into_local_test_database': True, 'table_counts': counts,
        'seat_ledger_mismatches': ledger, 'tokens_imported': token_count,
        'cloud_modified': False, 'archive_modified': False}, ensure_ascii=True), flush=True)


if __name__ == '__main__':
    main()
