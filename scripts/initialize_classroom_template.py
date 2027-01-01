from pathlib import Path
import os
from sqlalchemy import create_engine
import sys
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'backend'))
from app.models import Base
from app.demo_installations import TEMPLATE
if '--confirm-copy-from-public' not in sys.argv:raise SystemExit('Requires --confirm-copy-from-public; source business tables are read only')
eng=create_engine(os.environ['DATABASE_URL'])
assert eng.dialect.name=='postgresql'
with eng.begin() as c:
 c.exec_driver_sql(f'CREATE SCHEMA "{TEMPLATE}"')
 for table in Base.metadata.sorted_tables:
  if table.name=='tokens':continue
  name=table.name
  c.exec_driver_sql(f'CREATE TABLE "{TEMPLATE}"."{name}" (LIKE public."{name}" INCLUDING ALL)')
  c.exec_driver_sql(f'INSERT INTO "{TEMPLATE}"."{name}" SELECT * FROM public."{name}"')
 c.exec_driver_sql(f'CREATE TABLE "{TEMPLATE}".manifest (source text NOT NULL)')
 c.exec_driver_sql(f"INSERT INTO \"{TEMPLATE}\".manifest VALUES ('explicit-reviewed-public-copy')")
print('Fixed classroom template initialized; public business data unchanged. Existing templates are never overwritten.')
