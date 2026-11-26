from pathlib import Path
from decimal import Decimal, ROUND_HALF_UP
import pymysql,re,json
p={}
for line in Path('Backend/src/main/resources/db.properties').read_text().splitlines():
 if line.strip() and not line.lstrip().startswith('#') and '=' in line:
  k,v=line.split('=',1);p[k.strip()]=v.strip()
m=re.search(r'jdbc:mysql://([^:/]+)(?::(\d+))?/([^?]+)',p['jdbc.url'])
c=pymysql.connect(host=m[1],port=int(m[2] or 3306),user=p['jdbc.username'],password=p['jdbc.password'],database=m[3],connect_timeout=8,read_timeout=15,cursorclass=pymysql.cursors.DictCursor)
report={}
with c.cursor() as q:
 q.execute('SET TRANSACTION READ ONLY')
 def get(key,sql):
  q.execute(sql);report[key]=q.fetchall();return report[key]
 get('orders_by_mode', '''SELECT settlement_version,settlement_mode,COUNT(*) n FROM pt_private_order WHERE deleted=0 AND order_source=0 AND paid_amount>0 GROUP BY settlement_version,settlement_mode''')
 get('cycles', '''SELECT cy.id,cy.order_id,cy.status,cy.standard_lesson_count,cy.commission_rate,cy.period_amount,cy.amount_percent,o.paid_amount,cy.start_at,cy.end_at FROM pt_private_settlement_cycle cy JOIN pt_private_order o ON o.id=cy.order_id WHERE o.deleted=0 AND o.order_source=0 ORDER BY cy.id''')
 details=get('details_and_ledger', '''SELECT d.id,d.settlement_type,d.order_id,d.appointment_id,d.course_amount,d.grade_amount,d.grade_rate,d.theoretical_amount,d.actual_amount,IFNULL((SELECT SUM(CASE WHEN t.tradeType=2 THEN -t.money ELSE t.money END) FROM coach_trade_detail t WHERE t.transactionNumber=d.trade_no AND t.status=1),0) original_ledger,IFNULL((SELECT SUM(CASE WHEN t.tradeType=2 THEN -t.money ELSE t.money END) FROM pt_private_settlement_adjustment a JOIN coach_trade_detail t ON t.transactionNumber=CONCAT('PT_MONTHLY_ADJUST_',a.id) AND t.status=1 WHERE a.settlement_detail_id=d.id),0) adjusted_ledger FROM pt_private_settlement_detail d''')
 report['detail_ledger_mismatches']=[r for r in details if r['actual_amount']!=r['original_ledger']+r['adjusted_ledger']]
 get('duplicate_transactions', '''SELECT transactionNumber,COUNT(*) n FROM coach_trade_detail WHERE transactionNumber REGEXP '^PT_(LESSON|MONTHLY|SALE|OTHER)_' AND status=1 GROUP BY transactionNumber HAVING COUNT(*)>1''')
 get('completed_lessons_without_ledger', '''SELECT a.id,a.order_id,o.settlement_version FROM pt_private_appointment a JOIN pt_private_order o ON o.id=a.order_id WHERE a.appointment_status=3 AND a.deleted=0 AND o.deleted=0 AND o.order_source=0 AND o.paid_amount>0 AND (CASE WHEN o.settlement_version=0 THEN CASE WHEN o.product_type_id=3 THEN 2 ELSE 1 END ELSE o.settlement_mode END)=1 AND NOT EXISTS(SELECT 1 FROM coach_trade_detail t WHERE t.transactionNumber=CONCAT('PT_LESSON_',a.id) AND t.status=1)''')
 incomes=get('income_adjustments', '''SELECT ia.id,ia.coach_id,ia.sale_refund,ia.subsidy,ia.violation,ia.leave_deduction,ia.other_amount,ia.net_amount,IFNULL((SELECT SUM(CASE WHEN t.tradeType=2 THEN -t.money ELSE t.money END) FROM coach_trade_detail t WHERE t.coachId=ia.coach_id AND t.status=1 AND t.transactionNumber IN (CONCAT('PT_SALE_REFUND_',ia.id),CONCAT('PT_OTHER_SUBSIDY_',ia.id),CONCAT('PT_OTHER_VIOLATION_',ia.id),CONCAT('PT_OTHER_LEAVE_',ia.id),CONCAT('PT_OTHER_ADJUST_',ia.id))),0) ledger FROM pt_coach_income_adjustment ia''')
 report['income_mismatches']=[r for r in incomes if r['net_amount']!=r['subsidy']+r['other_amount']-r['sale_refund']-r['violation']-r['leave_deduction'] or r['net_amount']!=r['ledger']]
 get('monthly_adjustments', '''SELECT settlement_detail_id,COUNT(*) n,SUM(actual_amount-before_amount) delta FROM pt_private_settlement_adjustment GROUP BY settlement_detail_id''')
 get('private_trade_totals', '''SELECT CASE WHEN transactionNumber REGEXP '^PT_LESSON_' THEN 'lesson' WHEN transactionNumber REGEXP '^PT_MONTHLY_' THEN 'monthly' WHEN transactionNumber REGEXP '^PT_SALE_' THEN 'sale' ELSE 'other' END category,COUNT(*) n,SUM(CASE WHEN tradeType=2 THEN -money ELSE money END) net FROM coach_trade_detail WHERE status=1 AND transactionNumber REGEXP '^PT_(LESSON|MONTHLY|SALE|OTHER)_' GROUP BY category''')
 get('historical_grade_only_lessons', '''SELECT d.id,d.order_id,o.order_no,o.product_name,o.paid_amount,o.refund_amount,o.lesson_count,a.coach_id,a.store_id,d.grade_rate,d.actual_amount,d.settled_at,r.id rule_id,r.commission_rate,r.lesson_fee,r.created_at rule_created_at,r.updated_at rule_updated_at,r.effective_time FROM pt_private_settlement_detail d JOIN pt_private_order o ON o.id=d.order_id JOIN pt_private_appointment a ON a.id=d.appointment_id LEFT JOIN pt_coach_fee_rule r ON r.id=(SELECT fr.id FROM pt_coach_fee_rule fr WHERE fr.coach_id=a.coach_id AND fr.rule_type=1 AND fr.status=1 AND fr.product_id IN(0,o.product_id) AND fr.store_id IN(0,a.store_id) AND (fr.effective_time IS NULL OR fr.effective_time<=NOW()) ORDER BY (CASE WHEN fr.product_id=0 THEN 0 ELSE 2 END + CASE WHEN fr.store_id=0 THEN 0 ELSE 1 END) DESC,fr.id LIMIT 1) WHERE d.settlement_type=1 AND d.course_amount IS NULL AND o.deleted=0 AND o.order_source=0''')
 get('withdrawals', '''SELECT status,COUNT(*) n,SUM(requested_amount) requested,SUM(actual_settlement_amount) settled,SUM(frozen_amount) frozen FROM pt_coach_withdrawal GROUP BY status''')
with c.cursor() as q:
 get('monthly_calculation_inputs', """SELECT d.id,d.order_id,d.coach_id,d.store_id,d.lesson_count,d.grade_rate,d.theoretical_amount,d.actual_amount,cy.standard_lesson_count,cy.commission_rate,cy.below_standard_lesson_fee,cy.period_amount,cy.start_at,cy.end_at,(SELECT COUNT(*) FROM pt_private_appointment a WHERE a.order_id=d.order_id AND a.deleted=0 AND a.appointment_status=3 AND TIMESTAMP(a.appointment_date,a.start_time)>=cy.start_at AND TIMESTAMP(a.appointment_date,a.start_time)<cy.end_at) total_period_lessons FROM pt_private_settlement_detail d JOIN pt_private_settlement_cycle cy ON cy.id=d.cycle_id WHERE d.settlement_type=2""")
 get('order35_52', """SELECT id,paid_amount,refund_amount,lesson_count,pay_status,settlement_version,order_status,created_at FROM pt_private_order WHERE id IN (35,52)""")
with c.cursor() as q:
 get('legacy_order_status', """SELECT o.id,o.order_status,o.paid_amount,o.refund_amount,b.status benefit_status,b.remaining_lessons FROM pt_private_order o LEFT JOIN pt_member_private_benefit b ON b.order_id=o.id WHERE o.settlement_version=0 AND o.deleted=0 AND o.order_source=0 AND o.paid_amount>0""")
c.rollback();c.close()
Path('logs/settlement-audit-results.json').write_text(json.dumps(report,ensure_ascii=False,default=str,indent=2))
for key in ['orders_by_mode','cycles','detail_ledger_mismatches','duplicate_transactions','completed_lessons_without_ledger','income_adjustments','income_mismatches','monthly_adjustments','private_trade_totals','withdrawals']:
 print(key,json.dumps(report[key],ensure_ascii=False,default=str))
print('historical_grade_only_lessons',len(report['historical_grade_only_lessons']))
