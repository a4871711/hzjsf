-- 独立控制客户端订单可见性，历史订单默认可见，不改变删除状态及账务。
-- 回滚应用代码后可保留该列；如需移除，先导出隐藏标记再执行 DROP COLUMN client_hidden。
ALTER TABLE pt_private_order
    ADD COLUMN client_hidden TINYINT NOT NULL DEFAULT 0 COMMENT '客户端隐藏:0显示1隐藏';
