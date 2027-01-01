import secrets
from concurrent.futures import ThreadPoolExecutor
import pytest
from sqlalchemy import text
from app.main import app
from app.db import Base, session
from app import db as database
from app import demo_installations as demo

@pytest.fixture
def isolated(setup,monkeypatch):
    eng=setup['factory'].kw['bind']
    if eng.dialect.name!='postgresql':pytest.skip('Requires dedicated PostgreSQL')
    template='demo_template_test_'+secrets.token_hex(6)
    with eng.begin() as c:
        c.exec_driver_sql(f'CREATE SCHEMA "{template}"')
        Base.metadata.create_all(c.execution_options(schema_translate_map={None:template}))
        for table in Base.metadata.sorted_tables:
            if table.name!='tokens':c.exec_driver_sql(f'INSERT INTO "{template}"."{table.name}" SELECT * FROM public."{table.name}"')
        c.exec_driver_sql(f'CREATE TABLE "{template}".manifest (version text)')
    monkeypatch.setattr(database,'engine',eng)
    monkeypatch.setattr(demo,'engine',eng)
    monkeypatch.setattr(demo,'TEMPLATE',template)
    app.dependency_overrides.pop(session)
    return setup

def login(s,key,who):
    header={'X-Demo-Installation':key}
    r=s['client'].post('/auth/login',headers=header,json={'phone':f'1380000000{who}','password':'test12345'})
    assert r.status_code==200,r.text
    return {**header,'Authorization':'Bearer '+r.json()['token']}

def test_two_installations_share_roles_locally_but_not_business_or_tokens(isolated):
    s=isolated;c=s['client'];a=secrets.token_hex(32);b=secrets.token_hex(32)
    da=login(s,a,3);db=login(s,b,3);pa=login(s,a,1);admin=login(s,a,5)
    t=c.post('/trips',headers=da,json={'date':s['date'],'time_window':'下午','origin':'A起点','destination':'A终点','capacity':3})
    assert t.status_code==201,t.text
    tid=t.json()['id']
    assert len(c.get('/trips',headers=pa).json())==1
    assert c.get('/trips',headers=db).json()==[]
    assert c.get('/trips',headers=s['headers'][3]).json()==[]
    assert c.get('/me',headers={**da,'X-Demo-Installation':b}).status_code==401
    o=c.post('/demands',headers=pa,json={'items':[{'date':s['date'],'time_window':'下午','origin':'A起点','destination':'A终点','people':1}]}).json()[0]['id']
    order=c.post(f'/trips/{tid}/applications',headers=pa,json={'occurrence_id':o}).json()['id']
    assert c.post(f'/agreements/{order}/confirm',headers=da).status_code==200
    assert c.get('/trips?mine=true',headers=da).json()[0]['reserved']==1
    assert c.get('/agreements',headers=db).json()==[]
    # A new login reuses its mutable copy, without reinitializing its trip/order.
    again=login(s,a,3)
    assert c.get('/trips?mine=true',headers=again).json()[0]['reserved']==1
    assert c.get('/admin/users',headers=admin).status_code==200
    switched=c.post('/auth/switch-space',headers=da,json={'role':'passenger'})
    assert switched.status_code==200
    assert len(c.get('/admin/users',headers=admin).json())==6
    assert len(c.get('/admin/users',headers=login(s,b,5)).json())==5
    assert c.post('/auth/logout',headers=again).status_code==200
    assert c.get('/me',headers=db).status_code==200

def test_concurrent_first_access_initializes_once_and_rejects_bad_keys(isolated):
    s=isolated;c=s['client'];key=secrets.token_hex(32)
    with ThreadPoolExecutor(2) as pool:
        results=list(pool.map(lambda _:login(s,key,3),range(2)))
    assert all(c.get('/me',headers=h).status_code==200 for h in results)
    assert c.get('/me',headers={'X-Demo-Installation':'public','Authorization':s['headers'][3]['Authorization']}).status_code==400
    assert c.get('/me',headers={'X-Demo-Installation':secrets.token_hex(32),'Authorization':s['headers'][3]['Authorization']}).status_code==401


def test_template_column_order_can_differ_after_historical_migrations(isolated,monkeypatch):
    eng=isolated['factory'].kw['bind']
    original=demo.TEMPLATE
    reordered='demo_template_test_'+secrets.token_hex(6)
    with eng.begin() as c:
        c.exec_driver_sql(f'CREATE SCHEMA "{reordered}"')
        for table in Base.metadata.sorted_tables:
            if table.name=='tokens':continue
            columns=','.join(f'"{col.name}"' for col in reversed(list(table.columns)))
            c.exec_driver_sql(f'CREATE TABLE "{reordered}"."{table.name}" AS SELECT {columns} FROM "{original}"."{table.name}"')
        c.exec_driver_sql(f'CREATE TABLE "{reordered}".manifest (version text)')
    monkeypatch.setattr(demo,'TEMPLATE',reordered)
    header=login(isolated,secrets.token_hex(32),3)
    assert isolated['client'].get('/me',headers=header).json()['name']=='车主甲'


def test_public_host_blocks_new_shared_logins_but_preserves_existing_sessions(isolated,monkeypatch):
    monkeypatch.setenv('RENDER','true')
    s=isolated;c=s['client']
    assert c.post('/auth/login',json={'phone':'13800000003','password':'test12345'}).status_code==403
    assert c.post('/auth/register',json={'phone':'13900000000','password':'test12345','name':'新用户'}).status_code==403
    assert c.get('/me',headers=s['headers'][3]).status_code==200
    fresh=login(s,secrets.token_hex(32),3)
    assert c.get('/me',headers=fresh).status_code==200
