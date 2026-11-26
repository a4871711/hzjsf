<template>
  <div>
    <template v-if="active">
      <el-form :inline="true" @submit.native.prevent="search">
        <el-form-item><el-input v-model="keyword" placeholder="优惠券名称（前缀搜索）" clearable /></el-form-item>
        <el-form-item><el-select v-model="status" placeholder="状态" clearable><el-option label="上架" :value="1" /><el-option label="下架" :value="2" /></el-select></el-form-item>
        <el-button type="primary" @click="search">搜索</el-button>
        <el-button v-if="checkBtn('sys:fitcard:save')" type="primary" @click="open()">添加</el-button>
      </el-form>
      <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
      <el-table :data="rows" v-loading="loading" border>
        <el-table-column prop="id" label="ID" width="75" />
        <el-table-column label="卡片类型" width="95"><template slot-scope="scope">优惠券</template></el-table-column>
        <el-table-column label="卡片分类" width="95"><template slot-scope="scope">优惠券</template></el-table-column>
        <el-table-column prop="couponName" label="优惠券名称" min-width="160" />
        <el-table-column prop="salePrice" label="单价" width="100" />
        <el-table-column prop="originalPrice" label="原价" width="100" />
        <el-table-column label="关联优惠券" min-width="240"><template slot-scope="scope"><div v-for="item in scope.row.items" :key="item.couponId">{{item.couponName}} × {{item.quantity}}张</div></template></el-table-column>
        <el-table-column prop="packQuantity" label="优惠券张数" width="110" />
        <el-table-column label="状态" width="95"><template slot-scope="scope"><el-switch :value="scope.row.status" :active-value="1" :inactive-value="2" :disabled="saving || !checkBtn('sys:fitcard:update')" @change="changeStatus(scope.row, $event)" /></template></el-table-column>
        <el-table-column label="操作" width="175"><template slot-scope="scope">
          <el-button v-if="checkBtn('sys:fitcard:update')" size="mini" type="success" :disabled="saving" @click="open(scope.row)">编辑</el-button>
          <el-button v-if="checkBtn('sys:fitcard:delete')" size="mini" type="danger" :disabled="saving" @click="remove(scope.row)">删除</el-button>
        </template></el-table-column>
      </el-table>
      <el-pagination style="margin-top: 15px" :current-page="page" :page-size="10" :total="total" layout="total, prev, pager, next" @current-change="changePage" />
    </template>
    <el-dialog :title="form.id ? '编辑优惠券' : '新增优惠券'" :visible.sync="visible" width="750px" :close-on-click-modal="false" :close-on-press-escape="!saving" :show-close="!saving">
      <el-form ref="form" :model="form" :rules="rules" label-width="120px" v-loading="editing">
        <el-form-item label="卡片类型"><el-select value="coupon" :disabled="!!form.id || saving" @change="backToCard"><el-option label="优惠券" value="coupon" /><el-option label="月卡" :value="0" /><el-option label="季卡" :value="1" /><el-option label="半年卡" :value="2" /><el-option label="年卡" :value="3" /><el-option label="次卡" :value="10" /></el-select></el-form-item>
        <el-form-item label="卡片分类"><el-radio-group v-model="selectedNature" :disabled="!!form.id || saving" @change="backToNature"><el-radio :label="0">普通卡</el-radio><el-radio :label="1">权益卡</el-radio><el-radio :label="2">企业卡</el-radio><el-radio :label="3">优惠券</el-radio></el-radio-group></el-form-item>
        <el-form-item label="优惠券名称" prop="couponName"><el-input v-model="form.couponName" maxlength="100" :disabled="saving" /></el-form-item>
        <el-form-item label="单价" prop="salePrice"><el-input v-model="form.salePrice" placeholder="整包售价，元" :disabled="saving" /></el-form-item>
        <el-form-item label="原价" prop="originalPrice"><el-input v-model="form.originalPrice" placeholder="整包原价，元" :disabled="saving" /></el-form-item>
        <el-form-item v-for="(item, index) in form.items" :key="index" :label="'关联优惠券' + (index + 1)">
          <el-select v-model="item.couponId" filterable remote :remote-method="searchOptions" :loading="optionLoading" :no-data-text="optionError || '暂无已上架的非新人专享券'" no-match-text="没有匹配的优惠券" @visible-change="optionsVisible" placeholder="选择或输入券名称搜索" :disabled="saving" style="width: 260px" @change="selectCoupon(item)">
            <el-option v-for="option in mergedOptions" :key="option.couponId" :label="option.couponName" :value="option.couponId" :disabled="form.items.some(other => other !== item && other.couponId === option.couponId)" />
          </el-select>
          <el-input-number v-model="item.quantity" :min="1" :max="100" :precision="0" :disabled="saving" controls-position="right" style="width: 100px" /> 张
          <el-button type="text" :disabled="form.items.length === 1 || saving" @click="form.items.splice(index, 1)">删除</el-button>
        </el-form-item>
        <el-form-item v-if="optionError || (!optionLoading && !options.length)"><el-alert :title="optionError || '暂无可关联优惠券，请先在优惠券管理中创建并上架非新人专享券；如已输入关键词，请清空后重试。'" :type="optionError ? 'error' : 'info'" :closable="false" show-icon /></el-form-item>
        <el-form-item><el-button size="small" :disabled="saving || form.items.length >= 100" @click="form.items.push({couponId: null, quantity: 1})">添加关联优惠券</el-button></el-form-item>
        <el-form-item label="优惠券张数"><strong>{{quantity}} 张</strong><span class="hint">按关联券数量自动合计，每包最多100张</span></el-form-item>
        <el-form-item label="状态"><el-radio-group v-model="form.status" :disabled="saving"><el-radio :label="1">上架</el-radio><el-radio :label="2">下架</el-radio></el-radio-group></el-form-item>
        <el-form-item><div class="hint">关联券来自优惠券管理，支持按券名搜索（如“不限新老团购季卡”）。仅选择已上架的非新人专享券；购买后按下单时的券规则发放。</div></el-form-item>
      </el-form>
      <el-alert v-if="dialogError" :title="dialogError" type="error" :closable="false" show-icon />
      <span slot="footer"><el-button :disabled="saving" @click="visible = false">取消</el-button><el-button type="primary" :loading="saving" :disabled="editing" @click="save">确认</el-button></span>
    </el-dialog>
  </div>
</template>

<script>
import http from '@/utils/httpRequest';
const blank = () => ({ id: null, couponName: '', salePrice: '', originalPrice: '', status: 1, items: [{ couponId: null, quantity: 1 }] });
async function request(path, data = {}, write = false) {
  const config = { url: http.adornUrl('/sys/fitcard/couponPack/' + path), method: write ? 'post' : 'get' };
  if (write) { config.contentType = 'json'; config.data = http.adornData(data, false, 'json'); }
  else config.params = http.adornParams(data);
  const res = await http(config);
  if (!res || res.code !== 0) throw new Error((res && res.msg) || '操作失败');
  return res;
}
export default {
  props: { active: Boolean },
  data() {
    return { rows: [], keyword: '', status: '', page: 1, total: 0, loading: false, error: '',
      visible: false, selectedNature: 3, optionError: '', form: blank(), saving: false, editing: false, dialogError: '', options: [], optionLoading: false,
      listVersion: 0, optionVersion: 0, editVersion: 0,
      rules: { couponName: [{ required: true, message: '请输入优惠券名称', trigger: 'blur' }],
        salePrice: [{ required: true, message: '请输入单价', trigger: 'blur' }],
        originalPrice: [{ required: true, message: '请输入原价', trigger: 'blur' }] } };
  },
  computed: {
    quantity() { return this.form.items.reduce((n, item) => n + (Number(item.quantity) || 0), 0); },
    mergedOptions() {
      const result = this.options.slice();
      this.form.items.forEach(item => {
        if (item.couponId && !result.some(option => option.couponId === item.couponId)) result.push({ couponId: item.couponId, couponName: item.couponName || ('优惠券 #' + item.couponId) });
      });
      return result;
    }
  },
  watch: { active: { immediate: true, handler(value) { if (value) this.load(); } } },
  beforeDestroy() { this.listVersion++; this.optionVersion++; this.editVersion++; },
  methods: {
    async load() {
      const version = ++this.listVersion;
      this.loading = true; this.error = '';
      try {
        const res = await request('list', { page: this.page, limit: 10, keyword: this.keyword.trim(), status: this.status });
        if (version !== this.listVersion) return;
        this.rows = res.page.list || []; this.total = res.page.totalCount;
      } catch (e) { if (version === this.listVersion) this.error = e.message || '加载失败，请点击搜索重试'; }
      finally { if (version === this.listVersion) this.loading = false; }
    },
    search() { this.page = 1; this.load(); },
    changePage(page) { this.page = page; this.load(); },
    async searchOptions(keyword = '') {
      const version = ++this.optionVersion;
      this.optionLoading = true; this.optionError = '';
      try {
        const res = await request('options', { keyword, packId: this.form.id || undefined });
        if (version === this.optionVersion) this.options = res.list || [];
      } catch (e) { if (version === this.optionVersion) this.optionError = e.message || '候选券加载失败，请重新展开重试'; }
      finally { if (version === this.optionVersion) this.optionLoading = false; }
    },
    optionsVisible(visible) { if (visible) this.searchOptions(); },
    selectCoupon(item) {
      const option = this.options.find(option => option.couponId === item.couponId);
      if (option) this.$set(item, 'couponName', option.couponName);
    },
    async open(row) {
      const version = ++this.editVersion;
      this.selectedNature = 3; this.form = blank(); this.form.id = row ? row.id : null; this.visible = true; this.dialogError = ''; this.editing = !!row;
      this.$nextTick(() => { if (this.$refs.form) this.$refs.form.clearValidate(); });
      this.searchOptions();
      if (!row) return;
      try {
        const res = await request('info', { id: row.id });
        if (version === this.editVersion && this.visible) { this.form = res.pack; this.editing = false; }
      } catch (e) { if (version === this.editVersion) this.dialogError = e.message || '详情加载失败，请关闭后重试'; }
    },
    backToCard(type) { if (type === 'coupon') return; this.visible = false; this.$emit('card', { type, nature: 0 }); },
    backToNature(nature) { if (nature === 3) return; this.visible = false; this.$emit('card', { type: '', nature }); },
    async save() {
      if (this.saving || this.editing) return;
      const valid = await new Promise(resolve => this.$refs.form.validate(resolve));
      if (!valid || this.saving || this.editing) return;
      for (const key of ['salePrice', 'originalPrice']) {
        if (!/^\d+(\.\d{1,2})?$/.test(String(this.form[key])) || Number(this.form[key]) <= 0 || Number(this.form[key]) > 99999999.99) {
          this.dialogError = '单价和原价须大于0且最多两位小数'; return;
        }
      }
      if (Number(this.form.originalPrice) < Number(this.form.salePrice)) { this.dialogError = '原价不能低于单价'; return; }
      const ids = this.form.items.map(item => item.couponId);
      if (!ids.length || ids.some(id => !id) || new Set(ids).size !== ids.length || this.quantity > 100 || this.form.items.some(item => !Number.isInteger(item.quantity) || item.quantity < 1)) {
        this.dialogError = '请选择不同的关联券，张数须为正整数且合计不超过100张'; return;
      }
      this.saving = true; this.dialogError = '';
      try {
        await request(this.form.id ? 'update' : 'save', this.form, true);
        this.visible = false; this.$message.success('保存成功'); this.load();
      } catch (e) { this.dialogError = e.message || '保存失败，请重试'; }
      finally { this.saving = false; }
    },
    async changeStatus(row, status) {
      if (this.saving) return;
      this.saving = true;
      try { await request('status', { id: row.id, status }, true); row.status = status; }
      catch (e) { this.error = e.message || '状态修改失败'; }
      finally { this.saving = false; }
    },
    async remove(row) {
      try { await this.$confirm('确定删除优惠券【' + row.couponName + '】？已有购买订单的商品只能下架。', '提示'); }
      catch (e) { return; }
      this.saving = true;
      try { await request('delete', { id: row.id }, true); this.search(); }
      catch (e) { this.error = e.message || '删除失败'; }
      finally { this.saving = false; }
    }
  }
};
</script>
<style scoped>
.hint { color: #909399; font-size: 12px; margin-left: 8px; }
</style>
