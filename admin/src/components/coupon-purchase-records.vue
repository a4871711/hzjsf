<template>
  <div>
    <el-form :inline="true" @submit.native.prevent>
      <el-form-item><el-input v-model="keyword" :placeholder="changeLog ? '姓名、手机号、操作账号或订单号' : '姓名、手机号、券名称或订单号'" clearable @keyup.enter.native="search" /></el-form-item>
      <el-form-item><el-select v-model="storeAddrId" placeholder="购买门店" clearable filterable><el-option v-for="store in stores" :key="store.storeAddrId" :value="store.storeAddrId" :label="store.storeName" /></el-select></el-form-item>
      <el-form-item><el-date-picker v-model="dates" type="daterange" value-format="yyyy-MM-dd" range-separator="至" start-placeholder="开始日期" end-placeholder="结束日期" /></el-form-item>
      <el-form-item><el-button type="primary" @click="search">查询</el-button><el-button @click="load">刷新</el-button></el-form-item>
    </el-form>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-table :data="rows" v-loading="loading" border>
      <el-table-column prop="memberName" label="姓名" min-width="120" />
      <el-table-column prop="phone" label="手机号码" width="150" />
      <template v-if="changeLog">
        <el-table-column label="原购买门店" min-width="150"><template slot-scope="s">{{s.row.beforeStoreName || '未指定'}}</template></el-table-column>
        <el-table-column prop="afterStoreName" label="变更后门店" min-width="150" />
        <el-table-column prop="operatorAccount" label="操作账号" width="140" />
        <el-table-column prop="reason" label="变更说明" min-width="180" show-overflow-tooltip />
        <el-table-column prop="createTime" label="操作时间" width="175" />
      </template>
      <template v-else>
        <el-table-column label="购买门店" min-width="150"><template slot-scope="s">{{s.row.purchaseStoreName || '未指定'}}</template></el-table-column>
        <el-table-column label="优惠券名称" min-width="220"><template slot-scope="s">{{couponNames(s.row)}}</template></el-table-column>
        <el-table-column label="支付金额" width="120"><template slot-scope="s">¥{{Number(s.row.paidAmount).toFixed(2)}}</template></el-table-column>
        <el-table-column prop="paidTime" label="支付时间" width="175" />
        <el-table-column v-if="checkBtn('sys:couponPurchase:changeStore')" label="操作" width="150" fixed="right"><template slot-scope="s"><el-button type="text" @click="openChange(s.row)">变更购买门店</el-button></template></el-table-column>
      </template>
      <el-table-column prop="orderNo" label="订单号" min-width="220" />
    </el-table>
    <el-pagination style="margin-top:20px" :current-page="page" :page-size="limit" :page-sizes="[10,20,50,100]" :total="total" layout="total, sizes, prev, pager, next" @current-change="changePage" @size-change="changeLimit" />
    <el-dialog title="变更优惠券购买门店" :visible.sync="visible" width="520px" :close-on-click-modal="false" :show-close="!saving" :close-on-press-escape="!saving">
      <el-form label-width="110px">
        <el-form-item label="原购买门店">{{originalStoreName || '未指定'}}</el-form-item>
        <el-form-item label="目标门店"><el-select v-model="form.storeAddrId" filterable placeholder="请选择购买门店" :disabled="saving"><el-option v-for="store in stores" :key="store.storeAddrId" :value="store.storeAddrId" :label="store.storeName" /></el-select></el-form-item>
        <el-form-item label="变更说明"><el-input v-model="form.reason" type="textarea" maxlength="500" :disabled="saving" /></el-form-item>
        <p class="hint">变更订单和收支的归属门店，优惠券仍按购买时的使用范围生效。</p>
      </el-form>
      <span slot="footer"><el-button :disabled="saving" @click="visible=false">取消</el-button><el-button type="primary" :loading="saving" @click="save">确定</el-button></span>
    </el-dialog>
  </div>
</template>
<script>
export default {
  props: { changeLog: { type: Boolean, default: false } },
  data() { return { rows: [], stores: [], keyword: '', storeAddrId: '', dates: [], page: 1, limit: 10, total: 0, loading: false, error: '', visible: false, saving: false, originalStoreName: '', form: {}, version: 0, disposed: false }; },
  created() { this.loadStores(); this.load(); },
  beforeDestroy() { this.disposed = true; this.version++; },
  methods: {
    couponNames(row) { return row.items && row.items.length ? row.items.map(item => item.couponName + ' ×' + item.quantity + '张').join('；') : row.couponName; },
    async loadStores() { try { const res = await this.apis.couponPurchase_stores(); if (!this.disposed) this.stores = res.list || []; } catch (e) { if (!this.disposed) this.$message.error(e.message || '门店列表获取失败'); } },
    search() { this.page = 1; this.load(); },
    changePage(page) { this.page = page; this.load(); },
    changeLimit(limit) { this.limit = limit; this.search(); },
    async load() {
      const version = ++this.version; this.loading = true; this.error = '';
      try {
        const dates = this.dates || [];
        const params = { page: this.page, limit: this.limit, keyword: this.keyword.trim(), storeAddrId: this.storeAddrId, dateFrom: dates[0] || '', dateTo: dates[1] || '' };
        const res = await (this.changeLog ? this.apis.couponStoreChange_list(params) : this.apis.couponPurchase_list(params));
        if (version !== this.version || this.disposed) return;
        this.rows = res.page.list || []; this.total = res.page.totalCount || 0;
      } catch (e) { if (version === this.version && !this.disposed) this.error = e.message || '记录获取失败'; }
      finally { if (version === this.version && !this.disposed) this.loading = false; }
    },
    openChange(row) {
      this.originalStoreName = row.purchaseStoreName || '';
      this.form = { id: row.id, expectedStoreAddrId: row.purchaseStoreAddrId == null ? null : row.purchaseStoreAddrId, storeAddrId: null, reason: '' };
      this.visible = true;
    },
    async save() {
      if (this.saving) return;
      if (!this.form.storeAddrId) { this.$message.error('请选择目标门店'); return; }
      if (String(this.form.storeAddrId) === String(this.form.expectedStoreAddrId)) { this.$message.error('请选择不同的购买门店'); return; }
      this.saving = true;
      try { await this.apis.couponPurchase_changeStore(this.form); if (!this.disposed) { this.$message.success('购买门店已变更'); this.visible = false; await this.load(); } }
      catch (e) { if (!this.disposed) this.$message.error(e.message || '购买门店变更失败'); }
      finally { this.saving = false; }
    }
  }
};
</script>
<style scoped>
.hint { color:#909399; line-height:1.8; margin-left:20px; }
</style>
