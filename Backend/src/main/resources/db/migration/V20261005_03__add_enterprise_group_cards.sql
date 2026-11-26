-- 企业团购卡：只新增表与菜单，历史会员卡不回填、不激活。
-- 回退时先停用菜单和入口，保留两表用于追溯；已转赠权益不可通过删表回滚。
CREATE TABLE IF NOT EXISTS enterprise_card_order (
 id BIGINT NOT NULL AUTO_INCREMENT,
 order_no VARCHAR(40) NOT NULL COMMENT '后台创建订单号',
 request_no VARCHAR(64) NOT NULL COMMENT '防重复创建标识',
 owner_id BIGINT NOT NULL COMMENT '绑定持卡会员',
 fit_card_id BIGINT NOT NULL COMMENT '来源企业卡配置',
 card_name VARCHAR(100) NOT NULL,
 card_type INT NOT NULL,
 days INT NOT NULL COMMENT '每张卡有效天数快照',
 quantity INT NOT NULL,
 store_addr_ids VARCHAR(2200) NOT NULL COMMENT '适用门店快照',
 remark VARCHAR(200) DEFAULT NULL,
 created_by BIGINT NOT NULL,
 created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 PRIMARY KEY(id), UNIQUE KEY uk_order_no(order_no), UNIQUE KEY uk_request_no(request_no), KEY idx_owner(owner_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='企业团购卡后台订单';
CREATE TABLE IF NOT EXISTS enterprise_group_card (
 id BIGINT NOT NULL AUTO_INCREMENT,
 order_id BIGINT NOT NULL,
 card_no VARCHAR(48) NOT NULL,
 owner_id BIGINT NOT NULL,
 status TINYINT NOT NULL DEFAULT 0 COMMENT '0待生效待转赠 1已转赠并生效',
 recipient_id BIGINT DEFAULT NULL,
 recipient_name VARCHAR(100) DEFAULT NULL,
 device_id BIGINT DEFAULT NULL,
 old_validity_date DATE DEFAULT NULL,
 new_validity_date DATE DEFAULT NULL,
 transferred_at DATETIME DEFAULT NULL,
 created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 PRIMARY KEY(id), UNIQUE KEY uk_card_no(card_no), KEY idx_order_status(order_id,status),
 KEY idx_owner_status(owner_id,status,id), KEY idx_recipient(recipient_id,status,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='企业团购卡逐张资产及转赠记录';

INSERT INTO sys_menu(parent_id,name,url,perms,type,icon,order_num)
SELECT 0,'会员管理',NULL,NULL,0,'fa fa-users',20 FROM dual
WHERE NOT EXISTS(SELECT 1 FROM sys_menu WHERE name='会员管理' AND parent_id=0 AND type=0);
SET @enterprise_parent=(SELECT MIN(menu_id) FROM sys_menu WHERE name='会员管理' AND parent_id=0 AND type=0);
INSERT INTO sys_menu(parent_id,name,url,perms,type,icon,order_num)
SELECT @enterprise_parent,'企业团购卡','modules/sys/enterpriseCard.html','sys:enterpriseCard:list',1,'fa fa-credit-card',21 FROM dual
WHERE NOT EXISTS(SELECT 1 FROM sys_menu WHERE url='modules/sys/enterpriseCard.html');
SET @enterprise_menu=(SELECT MIN(menu_id) FROM sys_menu WHERE url='modules/sys/enterpriseCard.html');
INSERT INTO sys_menu(parent_id,name,url,perms,type,icon,order_num)
SELECT @enterprise_menu,'创建团购订单',NULL,'sys:enterpriseCard:create',2,NULL,0 FROM dual
WHERE NOT EXISTS(SELECT 1 FROM sys_menu WHERE perms='sys:enterpriseCard:create');
-- 普通角色需在角色管理中分配菜单、创建权限及门店范围；不自动授予资产发放权限。
