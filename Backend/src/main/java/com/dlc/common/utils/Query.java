package com.dlc.common.utils;


import java.util.LinkedHashMap;
import java.util.Map;

import com.dlc.common.xss.SQLFilter;

/**
 * 查询参数
 *
 * @author chenshun
 * @email sunlightcs@gmail.com
 * @date 2017-03-14 23:15
 */
public class Query extends LinkedHashMap<String, Object> {
	private static final long serialVersionUID = 1L;
	//当前页码
    private int page;
    //每页条数
    private int limit;

    public Query(Map<String, Object> params){
        this.putAll(params);

        //分页参数（兼容未传 limit 而传 size 的调用方，避免 NPE）
        Object pageObj = params.get("page");
        Object limitObj = params.get("limit");
        if (limitObj == null || "".equals(limitObj.toString().trim())) {
            limitObj = params.get("size");
        }
        this.page = (pageObj == null || "".equals(pageObj.toString().trim()))
                ? 1
                : Integer.parseInt(pageObj.toString().trim());
        this.limit = (limitObj == null || "".equals(limitObj.toString().trim()))
                ? 10
                : Integer.parseInt(limitObj.toString().trim());
        if (this.page < 1) {
            this.page = 1;
        }
        if (this.limit < 1) {
            this.limit = 10;
        }
        this.put("offset", (page - 1) * limit);
        this.put("page", page);
        this.put("limit", limit);

        if (params.get("order") != null && !"".equals(params.get("order"))) {
            //防止SQL注入（因为sidx、order是通过拼接SQL实现排序的，会有SQL注入风险）
            String sidx = params.get("sidx").toString();
            String order = params.get("order").toString();
            this.put("sidx", SQLFilter.sqlInject(sidx));
            this.put("order", SQLFilter.sqlInject(order));
        }
    }


    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = page;
    }

    public int getLimit() {
        return limit;
    }

    public void setLimit(int limit) {
        this.limit = limit;
    }
}
