from conftest import trip, demand, apply
from app.models import Agreement, Trip

def test_contact_preferences_and_private_list_removal(setup):
    s=setup; c,h=s['client'],s['headers']
    assert c.put('/me/contact-settings', headers=h[3], json={'show_phone':False,'show_wechat':False}).status_code==200
    assert c.put('/me/contact-settings', headers=h[3], json={'show_phone':False,'show_wechat':True,'wechat':'driver_wechat','phone':'13912345678'}).status_code==200
    assert 'wechat' not in c.get('/users/3',headers=h[1]).json()
    t=trip(s); o=demand(s)[0]['id']; a=apply(s,t,o)
    aid=a
    with s['factory']() as db:
        row=db.get(Agreement,aid); row.status='confirmed';row.total_price_cents=8000
        db.get(Trip,t).reserved=row.people;db.commit()
    result=next(x for x in c.get('/agreements',headers=h[1]).json() if x['id']==aid)
    assert result['contact_phone']=='' and result['contact_wechat']=='driver_wechat'
    assert c.delete(f'/agreements/{aid}/list-entry',headers=h[2]).status_code==404
    assert c.delete(f'/agreements/{aid}/list-entry',headers=h[1]).status_code==400
    assert aid not in c.get('/me',headers=h[1]).json()['hidden_orders']
    with s['factory']() as db:
        row=db.get(Agreement,aid); row.date='2020-01-01'; row.time_window='14:00—16:00'; db.commit()
    assert c.delete(f'/agreements/{aid}/list-entry',headers=h[1]).status_code==200
    assert aid in c.get('/me',headers=h[1]).json()['hidden_orders']
    assert aid not in c.get('/me',headers=h[3]).json()['hidden_orders']
    with s['factory']() as db:
        assert db.get(Agreement,aid).status=='confirmed'
        assert db.get(Trip,t).reserved==1

    assert c.get('/me',headers=h[3]).json()['phone']=='13800000003'
    assert c.get('/me',headers=h[3]).json()['order_phone']=='13912345678'
    assert c.put('/me/contact-settings',headers=h[3],json={'phone':'13912345678','show_phone':True,'show_wechat':False}).status_code==200
    result=next(x for x in c.get('/agreements',headers=h[1]).json() if x['id']==aid)
    assert result['contact_phone']=='13912345678' and result['contact_wechat']==''
