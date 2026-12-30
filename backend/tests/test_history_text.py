from app.history_text import history_text
from app.models import Audit
from conftest import trip,demand,apply

def test_history_labels_match_android():
    for old,new in [('确认乘车，计入座位','车主接单'),('取消乘车约定','取消订单'),('车主取消行程','车主取消订单'),('乘客取消本次需求','乘客取消订单'),('乘客删除出行需求','乘客取消订单'),('接替车主，原行程 1 → 2','车主转移订单给新车主'),('车主接单','车主接单')]:
        assert history_text(old)==new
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
