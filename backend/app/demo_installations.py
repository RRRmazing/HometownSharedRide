"""Installation-owned PostgreSQL schemas. The credential is a private bearer capability."""
import hashlib
import re
from contextvars import ContextVar
from sqlalchemy import text, select, func
from .db import Base, engine

TEMPLATE = 'demo_template_v1'
installation_schema = ContextVar('installation_schema', default=None)
_known_schemas = set()


def schema_for(credential):
    if not re.fullmatch(r'[0-9a-f]{64}', credential):
        raise ValueError('Invalid installation credential')
    return 'demo_i_' + hashlib.sha256(credential.encode()).hexdigest()[:48]


def provision(credential, database_engine=None):
    target = schema_for(credential)
    eng = database_engine or engine
    if eng.dialect.name != 'postgresql':
        raise ValueError('Installation isolation requires PostgreSQL')
    if (id(eng),target) in _known_schemas:
        return target
    with eng.begin() as conn:
        key = int(hashlib.sha256(target.encode()).hexdigest()[:15], 16)
        conn.execute(text('SELECT pg_advisory_xact_lock(:key)'), {'key':key})
        if conn.execute(text('SELECT 1 FROM information_schema.schemata WHERE schema_name=:s'), {'s':target}).first():
            _known_schemas.add((id(eng),target))
            return target
        if not conn.execute(text('SELECT 1 FROM information_schema.tables WHERE table_schema=:s AND table_name=\'manifest\''), {'s':TEMPLATE}).first():
            raise ValueError('Demo master is not initialized')
        # Atomic DDL and inserts: no partially initialized installation is exposed.
        count = conn.execute(text("SELECT count(*) FROM information_schema.schemata WHERE schema_name LIKE 'demo_i_%'")).scalar_one()
        if count >= 500:
            raise ValueError('Demo installation capacity reached')
        conn.exec_driver_sql(f'CREATE SCHEMA "{target}"')
        mapped = conn.execution_options(schema_translate_map={None:target})
        Base.metadata.create_all(mapped)
        for table in Base.metadata.sorted_tables:
            if table.name == 'tokens':
                continue
            name = table.name
            columns = ','.join(f'"{column.name}"' for column in table.columns)
            conn.exec_driver_sql(f'INSERT INTO "{target}"."{name}" ({columns}) SELECT {columns} FROM "{TEMPLATE}"."{name}"')
            if 'id' in table.c and table.c.id.primary_key:
                maximum = conn.exec_driver_sql(f'SELECT max(id) FROM "{target}"."{name}"').scalar_one()
                if maximum:
                    conn.execute(text('SELECT setval(pg_get_serial_sequence(:t,\'id\'),:v,true)'), {'t':f'{target}.{name}','v':maximum})
    _known_schemas.add((id(eng),target))
    return target
