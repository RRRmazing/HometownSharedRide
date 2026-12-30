"""Explicit presentation repair for allowlisted legacy demo regions/points.

Never modifies user-entered coordinates, status, dates, accounts or seat counts.
The generated backup includes only the known public demo strings being replaced.
"""
import argparse
import json
from pathlib import Path
from sqlalchemy import text
from sqlalchemy.engine import make_url
from .demo_places import CATALOG, LEGACY_AREAS, demo_region, demo_point
from .demo_wording import meeting_point

LEGACY_POINTS = sorted({meeting_point(area) for area in LEGACY_AREAS} | {
    '镇中心广场东门', '天河客运站B口', '大学城南门', '镇中心广场', '客运站门口', ''})


def literal(value):
    return "'" + value.replace("'", "''") + "'"


def region_expr(column):
    return 'CASE ' + column + ' ' + ' '.join(
        f'WHEN {literal(old)} THEN {literal(demo_region(old))}' for old in LEGACY_AREAS) + ' ELSE ' + column + ' END'


def point_expr(alias, column):
    area = 'origin' if column == 'pickup' else 'destination'
    mapping = {**LEGACY_AREAS, **{p['region']: key for key, p in CATALOG.items()}}
    point = 'CASE ' + alias + '.' + area + ' ' + ' '.join(
        f'WHEN {literal(region)} THEN {literal(demo_point(CATALOG[key]["region"]))}' for region, key in mapping.items()) + f' ELSE {alias}.{column} END'
    if alias == 'a':
        # Use a linked demand's precise point inside the database; never copy
        # that private value into a local report or replace it with a demo POI.
        source = f'(SELECT o.{column} FROM occurrences o WHERE o.id=a.occurrence_id)'
        point = f"CASE WHEN {source} LIKE '%(%,%)' THEN {source} ELSE {point} END"
    allowed = ','.join(literal(value) for value in LEGACY_POINTS)
    return f'CASE WHEN {alias}.{column} IN ({allowed}) THEN {point} ELSE {alias}.{column} END'


def assignments(alias):
    values = {'origin': region_expr(f'{alias}.origin'), 'destination': region_expr(f'{alias}.destination')}
    if alias != 't':
        values.update({column: point_expr(alias, column) for column in ('pickup', 'dropoff')})
    return values


def condition(alias):
    return '(' + ' OR '.join(f'{alias}.{col} IS DISTINCT FROM ({expr})' for col, expr in assignments(alias).items()) + ')'


def preview_sql():
    return 'SELECT ' + ','.join(f'(SELECT count(*) FROM {table} {alias} WHERE {condition(alias)}) AS {table}'
                              for table, alias in (('trips','t'), ('occurrences','o'), ('agreements','a')))


def backup_sql():
    unions=[]
    regions=','.join(literal(value) for value in LEGACY_AREAS)
    points=','.join(literal(value) for value in LEGACY_POINTS)
    for table,alias in (('trips','t'),('occurrences','o'),('agreements','a')):
        fields=[]
        for column in assignments(alias):
            allowed=regions if column in ('origin','destination') else points
            fields += [literal(column), f'CASE WHEN {alias}.{column} IN ({allowed}) THEN {alias}.{column} ELSE NULL END']
        unions.append(f"SELECT {literal(table)} AS table_name,{alias}.id,jsonb_strip_nulls(jsonb_build_object({','.join(fields)})) AS old_public_fields FROM {table} {alias} WHERE {condition(alias)}")
    return ' UNION ALL '.join(unions)


def apply_sql():
    # An explicit, single server-side transaction. Lock order matches bookings.
    locks='\n'.join(f'PERFORM id FROM {table} {alias} WHERE {condition(alias)} ORDER BY id FOR UPDATE;'
                    for table,alias in (('trips','t'),('occurrences','o'),('agreements','a')))
    updates='\n'.join(f"UPDATE {table} {alias} SET " + ','.join(f'{column}=({expr})' for column,expr in assignments(alias).items()) + f' WHERE {condition(alias)};'
                      for table,alias in (('trips','t'),('occurrences','o'),('agreements','a')))
    return 'DO $demo_locations$ BEGIN\n' + locks + '\n' + updates + '\nEND $demo_locations$'


def main():
    from .db import engine
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--apply',action='store_true')
    args=parser.parse_args()
    url=make_url(str(engine.url))
    if engine.dialect.name!='postgresql' or url.host not in ('localhost','127.0.0.1') or not (url.database=='hometown_demo' or (url.database or '').startswith('test_')):
        raise SystemExit('CLI only supports explicit local demo/test PostgreSQL databases')
    with engine.begin() as connection:
        before=dict(connection.execute(text(preview_sql())).mappings().one())
        if args.apply:
            connection.execute(text(apply_sql()))
        after=dict(connection.execute(text(preview_sql())).mappings().one())
    print(json.dumps({'applied':args.apply,'before':before,'after':after},ensure_ascii=False))


if __name__=='__main__':
    main()
