<template>
  <div class="enterprise-page">
    <h2>企业团购卡</h2>
    <p class="muted">后台创建订单并绑定会员，生成多张待生效卡；会员转赠成功后为接收方开通或叠加有效期。</p>
    <el-form :inline="true" @submit.native.prevent="search">
      <el-form-item><el-input v-model.trim="filters.orderNo" placeholder="完整订单号" clearable /></el-form-item>
      <el-form-item><el-input v-model.trim="filters.ownerId" placeholder="绑定会员ID" clearable /></el-form-item>
      <el-form-item><el-button type="primary" @click="search">查询</el-button><el-button @click="reset">重置</el-button></el-form-item>
      <el-form-item><el-button v-if="checkBtn('sys:enterpriseCard:create')" type="primary" icon="el-icon-plus" @click="openCreate">创建订单</el-button></el-form-item>
    </el-form>
    <el-table :data="rows" v-loading="loading" border empty-text="暂无企业团购卡订单">
      <el-table-column prop="orderNo" label="订单号" min-width="200" show-overflow-tooltip />
      <el-table-column label="绑定会员" min-width="140"><template slot-scope="scope"><div>{{scope.row.ownerName || '未命名会员'}}</div><span class="muted">ID：{{scope.row.ownerId}}</span></template></el-table-column>
      <el-table-column prop="cardName" label="卡片" min-width="130" />
      <el-table-column label="每张天数" width="100"><template slot-scope="scope">{{scope.row.days}}天</template></el-table-column>
      <el-table-column prop="quantity" label="数量" width="70" />
      <el-table-column prop="pendingCount" label="待生效" width="85" />
      <el-table-column prop="givenCount" label="已转赠" width="85" />
      <el-table-column prop="storeNames" label="适用门店" min-width="170" show-overflow-tooltip />
      <el-table-column prop="remark" label="备注" min-width="120" show-overflow-tooltip />
      <el-table-column prop="createdAt" label="创建时间" width="165" />
      <el-table-column label="操作" width="120" fixed="right"><template slot-scope="scope"><el-button type="text" @click="openOrder(scope.row, false)">详情</el-button><el-button v-if="checkBtn('sys:enterpriseCard:update')" type="text" @click="openOrder(scope.row, true)">编辑</el-button></template></el-table-column>
    </el-table>
    <el-pagination class="pagination" :current-page="page" :page-size="limit" :total="total" layout="total, prev, pager, next" @current-change="changePage" />
    <el-drawer title="创建企业团购卡订单" :visible.sync="visible" size="620px" :wrapper-closable="!submitting" :before-close="beforeClose">
      <div class="drawer-body" v-loading="optionsLoading">
        <el-form label-width="130px" :disabled="submitting">
          <el-form-item label="绑定会员手机号" required><div class="lookup"><el-input v-model.trim="form.phone" placeholder="输入会员手机号" maxlength="11" @input="clearMember" @keyup.enter.native="lookup" /><el-button :loading="lookingUp" @click="lookup">查询</el-button></div></el-form-item>
          <div v-if="member" class="member">{{member.nickname || '未命名会员'}} <span>会员ID：{{member.userId}}</span><el-tag type="success" size="small">已核对</el-tag></div>
          <el-form-item label="卡种" required><el-select v-model="form.fitCardId" placeholder="选择企业有效期卡" @change="chooseProduct"><el-option v-for="p in products" :key="p.id" :label="p.cardName" :value="p.id" /></el-select><div class="muted">仅列出上架且未开启自动续费的企业有效期卡。</div></el-form-item>
          <el-form-item label="发放名称">企业团购卡</el-form-item>
          <el-form-item label="每张有效天数" required><el-input-number v-model="form.days" :min="1" :max="3650" :precision="0" /> 天</el-form-item>
          <el-form-item label="卡片数量" required><el-input-number v-model="form.quantity" :min="1" :max="500" :precision="0" /> 张</el-form-item>
          <el-form-item label="适用门店" required><el-select v-model="form.stores" multiple placeholder="请选择适用门店"><el-option v-for="s in selectableStores" :key="s.id" :value="s.id" :label="s.storeName" /></el-select></el-form-item>
          <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" :rows="3" maxlength="200" show-word-limit placeholder="例如：企业员工福利" /></el-form-item>
        </el-form>
        <el-alert :closable="false" type="info" show-icon :title="'生成 ' + form.quantity + ' 张，每张 ' + form.days + ' 天'" description="创建后绑定至指定会员账号，保持待生效。会员确认转赠后，对方立即获得权益。" />
        <div class="drawer-actions"><el-button :disabled="submitting" @click="visible=false">取消</el-button><el-button type="primary" :loading="submitting" :disabled="optionsLoading" @click="submit">创建订单</el-button></div>
      </div>
    </el-drawer>
    <el-drawer :title="editing ? '编辑企业团购卡订单' : '企业团购卡订单详情'" :visible.sync="orderVisible" size="85%" :wrapper-closable="!saving" :before-close="beforeOrderClose" @close="closeOrder">
      <div class="drawer-body order-detail" v-loading="orderLoading">
        <template v-if="orderDetail">
          <dl class="order-fields">
            <dt>订单号</dt><dd>{{orderDetail.orderNo}}</dd>
            <dt>绑定会员</dt><dd>{{orderDetail.ownerName || '未命名会员'}}（ID：{{orderDetail.ownerId}}）</dd>
            <dt>会员手机号</dt><dd>{{orderDetail.ownerPhone || '—'}}</dd>
            <dt>发放名称</dt><dd>{{orderDetail.cardName}}</dd>
            <dt>来源卡种</dt><dd>{{orderDetail.sourceCardName || '原卡种已移除'}}（ID：{{orderDetail.fitCardId}}）</dd>
            <dt>卡片权益</dt><dd>每张 {{orderDetail.days}} 天，共 {{orderDetail.quantity}} 张；待生效 {{orderDetail.pendingCount}} 张，已转赠 {{orderDetail.givenCount}} 张</dd>
            <dt>适用门店</dt><dd>{{orderDetail.storeNames || '—'}}</dd>
            <dt>创建信息</dt><dd>{{orderDetail.createdAt}} · 管理员 ID：{{orderDetail.createdBy}}</dd>
            <dt v-if="!editing">备注</dt><dd v-if="!editing"><span class="remark">{{orderDetail.remark || '—'}}</span></dd>
          </dl>
          <el-form v-if="editing" label-width="130px" :disabled="saving" class="edit-form">
            <template v-if="!rightsLocked">
              <el-form-item label="绑定会员手机号" required><div class="lookup"><el-input v-model.trim="editForm.phone" placeholder="输入会员手机号" maxlength="11" @input="clearEditMember" @keyup.enter.native="lookupEditMember" /><el-button :loading="editLookingUp" @click="lookupEditMember">查询</el-button></div></el-form-item>
              <div v-if="editMember" class="member">{{editMember.nickname || '未命名会员'}} <span>会员ID：{{editMember.userId}}</span><el-tag type="success" size="small">已核对</el-tag></div>
              <el-form-item label="每张有效天数" required><el-input-number v-model="editForm.days" :min="1" :max="3650" :precision="0" /> 天</el-form-item>
              <el-form-item label="适用门店" required><el-select v-model="editForm.stores" multiple :loading="editOptionsLoading" placeholder="请选择适用门店"><el-option v-for="s in selectableEditStores" :key="s.id" :value="s.id" :label="s.storeName" /></el-select></el-form-item>
            </template>
            <el-form-item label="备注"><el-input v-model="editForm.remark" type="textarea" :rows="3" maxlength="200" show-word-limit placeholder="请输入订单备注" /></el-form-item>
          </el-form>
          <el-alert v-if="editing" :title="rightsLocked ? '已有卡片转赠，当前只能修改备注。' : '尚未转赠，可修改绑定会员、每张天数、门店和备注。数量及来源卡种保持原值。'" type="info" :closable="false" show-icon />
          <h3>卡片及转赠记录</h3>
          <el-table :data="orderDetail.cards || []" border max-height="500" empty-text="暂无卡片记录">
            <el-table-column prop="cardNo" label="卡号" min-width="240" show-overflow-tooltip />
            <el-table-column label="状态" width="95"><template slot-scope="scope"><el-tag :type="Number(scope.row.status) === 0 ? 'warning' : 'success'" size="small">{{Number(scope.row.status) === 0 ? '待生效' : '已转赠'}}</el-tag></template></el-table-column>
            <el-table-column label="接收会员" min-width="170"><template slot-scope="scope"><template v-if="scope.row.recipientId">{{scope.row.recipientName || '未命名会员'}}<div class="muted">ID：{{scope.row.recipientId}}</div></template><span v-else>—</span></template></el-table-column>
            <el-table-column label="原到期日" width="135"><template slot-scope="scope">{{scope.row.oldValidityDate || '—'}}</template></el-table-column>
            <el-table-column label="到账后到期日" width="135"><template slot-scope="scope">{{scope.row.newValidityDate || '—'}}</template></el-table-column>
            <el-table-column label="转赠时间" width="165"><template slot-scope="scope">{{scope.row.transferredAt || '—'}}</template></el-table-column>
          </el-table>
          <p class="muted">到期日为转赠完成时的记录，后续续费不会改写这条记录。</p>
          <div class="drawer-actions"><el-button :disabled="saving" @click="orderVisible=false">关闭</el-button><el-button v-if="editing" type="primary" :loading="saving" :disabled="editOptionsLoading || editLookingUp" @click="saveOrder">保存修改</el-button><el-button v-else-if="checkBtn('sys:enterpriseCard:update')" type="primary" @click="startOrderEditing">编辑订单</el-button></div>
        </template>
        <el-alert v-else-if="!orderLoading" title="订单详情加载失败，请关闭后重试。" type="error" :closable="false" />
      </div>
    </el-drawer>
  </div>
</template>
<script>
const blankForm = () => ({ phone: '', ownerId: '', fitCardId: '', days: 30, quantity: 1, stores: [], remark: '' });
export default {
  data() { return { filters: {orderNo: '', ownerId: ''}, rows: [], page: 1, limit: 10, total: 0, loading: false, seq: 0,
    visible: false, form: blankForm(), member: null, products: [], stores: [], optionsLoading: false,
    lookingUp: false, lookupSeq: 0, queriedPhone: '', submitting: false, requestNo: '', signature: '',
    orderVisible: false, orderLoading: false, orderDetail: null, orderSeq: 0, editing: false, saving: false,
    editForm: blankForm(), editExpected: null, editMember: null, editQueriedPhone: '', editLookingUp: false,
    editLookupSeq: 0, editOptionsLoading: false, editStores: [], editProducts: [] }; },
  computed: {
    rightsLocked() { return this.orderDetail && Number(this.orderDetail.givenCount) > 0; },
    selectableEditStores() {
      const product = this.orderDetail && this.editProducts.find(p => String(p.id) === String(this.orderDetail.fitCardId));
      const ids = product && product.storeAddrIds ? String(product.storeAddrIds).split(',') : [];
      const selected = this.editExpected ? String(this.editExpected.storeAddrIds).split(',') : [];
      return this.editStores.filter(s => !ids.length || ids.includes(String(s.id)) || selected.includes(String(s.id)));
    },
    selectableStores() {
      const product = this.products.find(p => p.id === this.form.fitCardId);
      const ids = product && product.storeAddrIds ? String(product.storeAddrIds).split(',') : [];
      return this.stores.filter(s => !ids.length || ids.includes(String(s.id)));
    }
  },
  created() { this.load(); },
  beforeDestroy() { this.seq++; this.lookupSeq++; this.orderSeq++; this.editLookupSeq++; },
  methods: {
    error(e) { this.$message.error((e && (e.msg || e.message)) || '操作失败，请重试'); },
    async load() {
      const seq = ++this.seq; this.loading = true;
      try { const res = await this.apis.enterpriseCard_list({...this.filters, page: this.page, limit: this.limit});
        if (seq !== this.seq) return; this.rows = res.page.list || []; this.total = res.page.total || 0;
      } catch (e) { if (seq === this.seq) { this.rows = []; this.total = 0; this.error(e); } }
      finally { if (seq === this.seq) this.loading = false; }
    },
    search() { this.page = 1; this.load(); },
    reset() { this.filters = {orderNo: '', ownerId: ''}; this.search(); },
    changePage(page) { this.page = page; this.load(); },
    async openOrder(row, editing) {
      if (this.saving || (editing && !this.checkBtn('sys:enterpriseCard:update'))) return;
      const seq = ++this.orderSeq; this.editLookupSeq++; this.orderVisible = true; this.orderLoading = true; this.orderDetail = null; this.editing = false;
      try { const res = await this.apis.enterpriseCard_info({id: row.id});
        if (seq !== this.orderSeq) return; this.orderDetail = res.data; if (editing) await this.startOrderEditing();
      } catch (e) { if (seq === this.orderSeq) this.error(e); }
      finally { if (seq === this.orderSeq) this.orderLoading = false; }
    },
    beforeOrderClose(done) { if (!this.saving) done(); },
    closeOrder() { this.orderSeq++; this.editLookupSeq++; this.orderLoading = false; this.editOptionsLoading = false; this.editLookingUp = false; },
    async startOrderEditing() {
      if (!this.orderDetail || this.saving || !this.checkBtn('sys:enterpriseCard:update')) return;
      const order = this.orderDetail; const seq = this.orderSeq; this.editLookupSeq++; this.editing = true;
      this.editForm = {phone: order.ownerPhone || '', ownerId: String(order.ownerId), days: Number(order.days), stores: String(order.storeAddrIds).split(',').map(Number), remark: order.remark || ''};
      this.editExpected = {ownerId: order.ownerId, days: order.days, storeAddrIds: order.storeAddrIds, remark: order.remark == null ? null : order.remark};
      this.editMember = {userId: order.ownerId, nickname: order.ownerName}; this.editQueriedPhone = this.editForm.phone; this.editLookingUp = false;
      this.editStores = []; this.editProducts = []; this.editOptionsLoading = false;
      if (this.rightsLocked) return;
      this.editOptionsLoading = true;
      try { const res = await this.apis.enterpriseCard_options(); if (seq === this.orderSeq) { this.editStores = res.data.stores || []; this.editProducts = res.data.products || []; } }
      catch (e) { if (seq === this.orderSeq) this.error(e); }
      finally { if (seq === this.orderSeq) this.editOptionsLoading = false; }
    },
    clearEditMember() { this.editMember = null; this.editForm.ownerId = ''; this.editQueriedPhone = ''; this.editLookupSeq++; this.editLookingUp = false; },
    async lookupEditMember() {
      if (this.saving || this.editLookingUp || this.rightsLocked) return;
      this.clearEditMember();
      if (!/^1[3-9][0-9]{9}$/.test(this.editForm.phone)) return this.$message.error('请输入正确的11位手机号');
      const phone = this.editForm.phone; const seq = ++this.editLookupSeq; this.editLookingUp = true;
      try { const res = await this.apis.enterpriseCard_member({phone}); if (seq === this.editLookupSeq && phone === this.editForm.phone) { this.editMember = res.data; this.editForm.ownerId = String(res.data.userId); this.editQueriedPhone = phone; } }
      catch (e) { if (seq === this.editLookupSeq) this.error(e); }
      finally { if (seq === this.editLookupSeq) this.editLookingUp = false; }
    },
    async saveOrder() {
      if (this.saving || this.orderLoading || this.editOptionsLoading || this.editLookingUp || !this.orderDetail || !this.editExpected) return;
      if (!this.rightsLocked && (!this.editMember || this.editQueriedPhone !== this.editForm.phone || String(this.editMember.userId) !== this.editForm.ownerId)) return this.$message.error('请先通过手机号查询并核对绑定会员');
      if (!Number.isInteger(this.editForm.days) || this.editForm.days < 1 || this.editForm.days > 3650 || !this.editForm.stores.length) return this.$message.error('请填写正确的天数和适用门店');
      const data = {id: this.orderDetail.id, ownerId: this.editForm.ownerId, days: this.editForm.days, storeAddrIds: this.editForm.stores.join(','), remark: this.editForm.remark, expected: this.editExpected};
      const seq = this.orderSeq; this.saving = true;
      try { const res = await this.apis.enterpriseCard_update(data);
        if (seq !== this.orderSeq) return; this.orderDetail = res.data; this.editing = false; this.$message.success('订单修改成功'); this.load();
      } catch (e) { if (seq === this.orderSeq) this.error(e); }
      finally { this.saving = false; }
    },
    async openCreate() {
      if (this.optionsLoading) return;
      this.form = blankForm(); this.clearMember(); this.requestNo = ''; this.signature = ''; this.visible = true;
      this.optionsLoading = true;
      try { const res = await this.apis.enterpriseCard_options(); this.products = res.data.products || []; this.stores = res.data.stores || []; }
      catch (e) { this.products = []; this.stores = []; this.error(e); }
      finally { this.optionsLoading = false; }
    },
    beforeClose(done) { if (!this.submitting) done(); },
    clearMember() { this.member = null; this.form.ownerId = ''; this.queriedPhone = ''; this.lookupSeq++; this.lookingUp = false; },
    async lookup() {
      if (this.submitting || this.lookingUp) return;
      this.clearMember();
      if (!/^1[3-9][0-9]{9}$/.test(this.form.phone)) return this.$message.error('请输入正确的11位手机号');
      const phone = this.form.phone; const seq = ++this.lookupSeq; this.lookingUp = true;
      try { const res = await this.apis.enterpriseCard_member({phone}); if (seq === this.lookupSeq && phone === this.form.phone) { this.member = res.data; this.form.ownerId = String(res.data.userId); this.queriedPhone = phone; } }
      catch (e) { if (seq === this.lookupSeq) this.error(e); }
      finally { if (seq === this.lookupSeq) this.lookingUp = false; }
    },
    chooseProduct() {
      const p = this.products.find(p => p.id === this.form.fitCardId);
      if (p && Number(p.validity) > 0) this.form.days = Math.min(Number(p.validity), 3650);
      this.form.stores = this.selectableStores.map(s => s.id);
    },
    async submit() {
      if (this.submitting) return;
      if (!this.member || this.queriedPhone !== this.form.phone || String(this.member.userId) !== this.form.ownerId) return this.$message.error('请先通过手机号查询并核对绑定会员');
      if (!this.form.fitCardId || !this.form.stores.length) return this.$message.error('请选择卡种和适用门店');
      if (!Number.isInteger(this.form.days) || this.form.days < 1 || this.form.days > 3650 || !Number.isInteger(this.form.quantity) || this.form.quantity < 1 || this.form.quantity > 500) return this.$message.error('请填写有效的天数和数量');
      const data = {ownerId: this.form.ownerId, fitCardId: this.form.fitCardId, days: this.form.days, quantity: this.form.quantity, storeAddrIds: this.form.stores.join(','), remark: this.form.remark};
      const signature = JSON.stringify(data);
      if (signature !== this.signature) { this.signature = signature; this.requestNo = 'QG_' + Date.now() + '_' + Math.random().toString(36).slice(2); }
      this.submitting = true;
      try { await this.apis.enterpriseCard_create({...data, requestNo: this.requestNo}); this.visible = false; this.$message.success('企业团购卡订单创建成功'); this.search(); }
      catch (e) { this.error(e); }
      finally { this.submitting = false; }
    }
  }
};
</script>
<style scoped>
.enterprise-page h2 { margin-top: 0; }
.muted { color: #909399; font-size: 13px; line-height: 22px; }
.pagination { margin-top: 20px; }
.drawer-body { padding: 0 26px 30px; overflow-y: auto; height: calc(100vh - 100px); }
.lookup { display: flex; gap: 10px; }
.member { margin: 0 0 20px 130px; padding: 14px; background: #f3f8ff; border-radius: 8px; }
.member span { display: block; margin: 8px 0; color: #606266; }
.drawer-actions { display: flex; justify-content: flex-end; margin-top: 24px; }
.order-fields { display: grid; grid-template-columns: 130px minmax(0, 1fr); gap: 16px 20px; line-height: 24px; }
.order-fields dt { color: #909399; }
.order-fields dd { margin: 0; word-break: break-all; }
.remark { white-space: pre-wrap; }
.edit-form { margin: 24px 0; max-width: 700px; }
</style>
