-- 历史其它收入没有可靠门店来源，保留 NULL，由管理员核对后补齐。
ALTER TABLE pt_coach_income_adjustment
  ADD COLUMN store_id BIGINT NULL COMMENT '结算门店 store_address.storeAddrId',
  ADD KEY idx_income_store_created (store_id, created_at);
