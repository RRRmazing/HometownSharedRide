from conftest import familiar
from app.history_text import history_text
from app.models import Audit
from conftest import trip,demand,apply

def test_history_labels_match_android():
    for old,new in [('确认乘车，计入座位','车主接单'),('取消乘车约定','取消订单'),('车主取消行程','车主取消订单'),('乘客取消本次需求','乘客取消订单'),('乘客删除出行需求','乘客取消订单'),('接替车主，原行程 1 → 2','车主转移订单给新车主'),('车主接单','车主接单')]:
        assert history_text(old)==new
    assert history_text('车主转移订单给新车主#4','车主乙')=='车主转移订单给【车主乙】'
    assert history_text('车主转移订单给新车主#4')=='车主转移订单给新车主'
    assert history_text('seed_order_contact:cloud_v1') is None
    assert history_text('') is None

def test_history_api_hides_internal_markers_without_rewriting_audits(setup):
    s=setup;c,h=s['client'],s['headers'];aid=apply(s,trip(s),demand(s)[0]['id'])
    raw=['seed_order_contact:cloud_v1','确认乘车，计入座位','接替车主，原行程 1 → 2']
    with s['factory']() as db:
        for text in raw:db.add(Audit(actor_id=3,agreement_id=aid,action=text))
        db.commit()
    result=c.get(f'/agreements/{aid}/history',headers=h[1])
    assert result.status_code==200
    actions=[x['action'] for x in result.json()]
    assert actions[0].startswith('【') and actions[0].endswith('】接单')
    assert actions[1].startswith('【') and actions[1].endswith('】转移订单给新车主')
    own=c.get(f'/agreements/{aid}/history',headers=h[3]).json()
    assert [x['action'] for x in own]==['【我】接单','【我】转移订单给新车主']
    assert c.get(f'/agreements/{aid}/history',headers=h[2]).status_code==403
    with s['factory']() as db:
        from sqlalchemy import select
        assert list(db.scalars(select(Audit.action).where(Audit.agreement_id==aid).order_by(Audit.id)))==raw


def test_transfer_history_names_both_drivers(setup):
    s=setup;c,h=s['client'],s['headers'];aid=apply(s,trip(s),demand(s)[0]['id'])
    assert c.post(f'/agreements/{aid}/confirm',headers=h[3],json={'expected_price_cents':12000}).status_code==200
    t2=trip(s,4)
    familiar(s)
    tr=c.post(f'/agreements/{aid}/transfer',headers=h[3],json={'target_trip_id':t2}).json()['id']
    assert c.post(f'/transfers/{tr}/accept',headers=h[4]).status_code==200
    row=[x['action'] for x in c.get(f'/agreements/{aid}/history',headers=h[1]).json()]
    assert any(x=='【车主甲】接单' for x in row)
    assert any(x=='【车主甲】转移订单给【车主乙】' for x in row)
    new_driver=[x['action'] for x in c.get(f'/agreements/{aid}/history',headers=h[4]).json()]
    assert any(x=='【车主甲】转移订单给【车主乙】' for x in new_driver)
    old_driver=[x['action'] for x in c.get(f'/agreements/{aid}/history',headers=h[3]).json()]
    assert old_driver==['【我】接单','【我】转移订单给【车主乙】']

def test_legacy_transfer_history_infers_previous_driver_and_target(setup):
    s=setup;c,h=s['client'],s['headers'];aid=apply(s,trip(s,4),demand(s)[0]['id'])
    with s['factory']() as db:
        db.add(Audit(actor_id=3,agreement_id=aid,action='车主接单'))
        db.add(Audit(actor_id=4,agreement_id=aid,action='车主转移订单给新车主'))
        db.commit()
    actions=[x['action'] for x in c.get(f'/agreements/{aid}/history',headers=h[1]).json()]
    assert actions==['【车主甲】接单','【车主甲】转移订单给【车主乙】']
