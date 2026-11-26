"""Bounded repair: dry-run by default; --apply commits after locked invariants and backup."""
from pathlib import Path
import pymysql, re, json, sys, os, datetime
root = Path(__file__).resolve().parent.parent
props = {}
for line in (root / 'Backend/src/main/resources/db.properties').read_text().splitlines():
    if line.strip() and not line.lstrip().startswith('#') and '=' in line:
        k, v = line.split('=', 1); props[k.strip()] = v.strip()
m = re.search(r'jdbc:mysql://([^:/]+)(?::(\d+))?/([^?]+)', props['jdbc.url'])
c = pymysql.connect(host=m[1], port=int(m[2] or 3306), user=props['jdbc.username'], password=props['jdbc.password'], database=m[3], connect_timeout=8, read_timeout=20, cursorclass=pymysql.cursors.DictCursor)
apply = '--apply' in sys.argv
stamp = datetime.datetime.now().strftime('%Y%m%d-%H%M%S')
report = {'action': 'apply' if apply else 'preview', 'before': {}, 'after': {}}
try:
    with c.cursor() as q:
        if not apply: q.execute('SET TRANSACTION READ ONLY')
        lock = ' FOR UPDATE' if apply else ''
        def read(sql, args=()):
            q.execute(sql, args); return list(q.fetchall())
        benefits = read('SELECT * FROM pt_member_private_benefit WHERE order_id IN (90,102,103) ORDER BY id' + lock)
        orders = read('SELECT * FROM pt_private_order WHERE id IN (90,102,103) ORDER BY id' + lock)
        apts = read('SELECT * FROM pt_private_appointment WHERE order_id IN (90,102,103) ORDER BY id' + lock)
        product = read('SELECT * FROM pt_product WHERE id=23' + lock)[0]
        details = read('SELECT * FROM pt_private_settlement_detail WHERE order_id IN (90,102,103) ORDER BY id' + lock)
        cycles = read('SELECT * FROM pt_private_settlement_cycle WHERE order_id IN (90,102,103) ORDER BY id' + lock)
        trades = read('SELECT * FROM coach_trade_detail WHERE orderNo IN (SELECT order_no FROM pt_private_order WHERE id IN (90,102,103)) ORDER BY id' + lock)
        read('SELECT id FROM pt_coach WHERE id=6' + lock)
        rules = read('SELECT * FROM pt_coach_fee_rule WHERE coach_id=6 AND product_id=23 AND store_id=79 ORDER BY id' + lock)
        assert len(orders)==3 and len(benefits)==3
        assert product['settlement_mode']==2 and product['settlement_cycle_config'] in (None, '', '[]')
        assert product['lesson_limit_type']==1 and product['validity_days']==30
        for order in orders:
            if order['id']==90: continue
            assert order['product_id']==23 and order['product_type_id']==3 and order['settlement_mode']==1
            assert order['order_status']==2 and order['pay_status']==2 and order['order_source']==0
            assert order['settlement_version']==1 and order['validity_days']==30 and order['lesson_count']==8
            assert order['lesson_limit_type']==1 and order['settlement_cycle_config'] is None
            assert order['refund_amount']==0 and order['paid_amount']==2080
            assert order['settlement_started_at'] is None and order['settlement_closed_at'] is None
            assert not order['settlement_adjust_days'] and not order['settlement_pause_seconds']
            benefit = next(b for b in benefits if b['order_id']==order['id'])
            assert benefit['used_lessons']==0 and benefit['pause_started_at'] is None
            assert not any(a['order_id']==order['id'] and a['appointment_status'] in (3,4) for a in apts)
            assert not any(d['order_id']==order['id'] for d in details+cycles)
            assert not any(t['orderNo']==order['order_no'] and not str(t['transactionNumber']).startswith('PT_SALE_') for t in trades)
        historical = next(o for o in orders if o['id']==90)
        assert historical['settlement_mode']==1 and historical['coach_id']==6 and historical['store_id']==79
        assert not any(r['rule_type']==1 for r in rules)
        monthly = [r for r in rules if r['rule_type']==3 and r['status']==1]
        assert len(monthly)==1 and monthly[0]['commission_rate']==40
        report['before'] = dict(orders=orders, benefits=benefits, appointments=apts, details=details, cycles=cycles, trades=trades, rules=rules)
        report['plan'] = {'cycle_orders':[102,103], 'historical_lesson_order':90, 'new_rule':{'coach_id':6,'product_id':23,'store_id':79,'rule_type':1,'commission_rate':40}, 'historical_income_unchanged':True}
        target = root / 'logs' / ('settlement-mode-' + stamp + '-' + report['action'] + '.json')
        def save():
            fd=os.open(str(target), os.O_WRONLY|os.O_CREAT|os.O_TRUNC, 0o600)
            with os.fdopen(fd,'w') as f: json.dump(report,f,ensure_ascii=False,default=str,indent=2)
        save()
        if apply:
            q.execute("UPDATE pt_private_order SET settlement_mode=2, updated_at=NOW() WHERE id IN (102,103) AND settlement_mode=1")
            assert q.rowcount==2
            q.execute("INSERT INTO pt_coach_fee_rule (coach_id,product_id,store_id,rule_name,rule_type,lesson_fee,commission_rate,effective_time,status,created_at,updated_at) VALUES (6,23,79,'历史按节订单90兼容规则（不追溯已结课程）',1,0,40,NOW(),1,NOW(),NOW())")
            report['new_rule_id']=q.lastrowid
            after_orders=read('SELECT * FROM pt_private_order WHERE id IN (90,102,103) ORDER BY id')
            for before, after in zip(orders, after_orders):
                expected=dict(before)
                if before['id']!=90:
                    expected['settlement_mode']=2; expected['updated_at']=after['updated_at']
                assert expected==after
            assert benefits==read('SELECT * FROM pt_member_private_benefit WHERE order_id IN (90,102,103) ORDER BY id')
            assert details==read('SELECT * FROM pt_private_settlement_detail WHERE order_id IN (90,102,103) ORDER BY id')
            assert trades==read('SELECT * FROM coach_trade_detail WHERE orderNo IN (SELECT order_no FROM pt_private_order WHERE id IN (90,102,103)) ORDER BY id')
            report['after']['orders']=after_orders
            report['verified_before_commit']=True
            save(); c.commit(); report['committed']=True; save()
        else: c.rollback()
        print(json.dumps({'report':str(target), 'committed':report.get('committed',False), 'plan':report['plan'], 'new_rule_id':report.get('new_rule_id')},ensure_ascii=False))
except Exception:
    c.rollback(); raise
finally: c.close()
