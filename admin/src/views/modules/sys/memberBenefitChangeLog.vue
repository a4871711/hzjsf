<template>
  <div class="contract-change-log">
    <h2>私教合同变更记录</h2>
    <p class="page-tip">查看合同课时、有效期、门店、销售人、服务人员及请假变更。记录按操作时间倒序展示。</p>
    <el-form :inline="true" @submit.native.prevent="search">
      <el-form-item><el-input v-model.trim="filters.memberKeyword" placeholder="会员姓名/手机号" clearable @keyup.enter.native="search" /></el-form-item>
      <el-form-item><el-input v-model.trim="filters.orderNo" placeholder="来源订单号" clearable @keyup.enter.native="search" /></el-form-item>
      <el-form-item>
        <el-select v-model="filters.actionName" placeholder="操作类型" clearable>
          <el-option v-for="action in actions" :key="action" :label="action" :value="action" />
        </el-select>
      </el-form-item>
      <el-form-item><el-button type="primary" @click="search">查询</el-button><el-button @click="reset">重置</el-button></el-form-item>
    </el-form>
    <el-table v-loading="loading" :data="rows" border empty-text="暂无合同变更记录">
      <el-table-column prop="createdAt" label="操作时间" width="165" />
      <el-table-column label="会员" min-width="140">
        <template slot-scope="scope"><div>{{ scope.row.memberName || '—' }}</div><div>{{ scope.row.memberMobile || '—' }}</div></template>
      </el-table-column>
      <el-table-column prop="benefitNo" label="合同编号" min-width="180" show-overflow-tooltip />
      <el-table-column prop="orderNo" label="来源订单" min-width="200" show-overflow-tooltip />
      <el-table-column prop="productName" label="私教商品" min-width="140" />
      <el-table-column prop="actionName" label="操作类型" width="125" />
      <el-table-column label="操作人" min-width="120">
        <template slot-scope="scope">{{ scope.row.operatorName || '已删除账号' }}（ID: {{ scope.row.operatorId }}）</template>
      </el-table-column>
      <el-table-column label="变更内容" min-width="280">
        <template slot-scope="scope">
          <div v-for="(change, index) in scope.row.changes" :key="index" class="change-line">{{ change }}</div>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination class="pagination" :current-page="page" :page-size="limit" :total="total" :page-sizes="[10, 20, 50, 100]"
      layout="total, sizes, prev, pager, next, jumper" @current-change="changePage" @size-change="changeSize" />
  </div>
</template>

<script>
const fieldNames = {
  status: '合同状态', totalLessons: '总课时', remainingLessons: '剩余课时',
  storeId: '所属门店ID', coachId: '默认服务人ID', salesCoachId: '销售人ID',
  serviceCoachIds: '服务人员ID', expireAt: '到期时间', pauseStartedAt: '请假开始时间', pauseEndsAt: '请假结束时间',
  settlementAdjustDays: '最后一期调整天数'
};
export default {
  data() {
    return {
      filters: { memberKeyword: '', orderNo: '', actionName: '' },
      actions: ['调整总课时', '调整有效期', '变更门店', '变更销售人', '变更服务人', '增加服务人员', '移除服务人员', '开始请假', '结束请假'],
      rows: [], loading: false, page: 1, limit: 10, total: 0, requestSeq: 0
    };
  },
  created() { this.load(); },
  beforeDestroy() { this.requestSeq++; },
  methods: {
    search() { this.page = 1; this.load(); },
    reset() { this.filters = { memberKeyword: '', orderNo: '', actionName: '' }; this.search(); },
    changePage(page) { this.page = page; this.load(); },
    changeSize(limit) { this.limit = limit; this.search(); },
    async load() {
      const seq = ++this.requestSeq;
      this.loading = true;
      try {
        const res = await this.apis.memberBenefit_changeLogList({ ...this.filters, page: this.page, limit: this.limit });
        if (seq !== this.requestSeq) return;
        this.rows = ((res.page && res.page.list) || []).map(row => ({ ...row, changes: this.changes(row) }));
        this.total = res.page ? res.page.totalCount : 0;
      } catch (e) {
        if (seq !== this.requestSeq) return;
        this.rows = [];
        this.total = 0;
        this.$message.error((e && (e.msg || e.message)) || '变更记录加载失败');
      } finally {
        if (seq === this.requestSeq) this.loading = false;
      }
    },
    displayValue(key, value) {
      if (value == null || value === '') return '未设置';
      if (key === 'status') return ({ 1: '生效中', 2: '已用完', 3: '已过期', 4: '已退款', 5: '请假中' })[value] || String(value);
      if (Array.isArray(value)) return value.length ? value.join('、') : '无';
      return typeof value === 'object' ? JSON.stringify(value) : String(value);
    },
    changes(row) {
      try {
        const before = JSON.parse(row.oldValue || '{}');
        const after = JSON.parse(row.newValue || '{}');
        if (!before || !after || typeof before !== 'object' || typeof after !== 'object') return ['记录格式异常'];
        const keys = Array.from(new Set(Object.keys(before).concat(Object.keys(after))));
        const lines = keys.filter(key => JSON.stringify(before[key]) !== JSON.stringify(after[key]))
          .map(key => (fieldNames[key] || key) + '：' + this.displayValue(key, before[key]) + ' → ' + this.displayValue(key, after[key]));
        return lines.length ? lines : ['无字段变化'];
      } catch (e) { return ['记录格式异常']; }
    }
  }
};
</script>

<style scoped>
.page-tip { color: #909399; line-height: 1.6; }
.pagination { margin-top: 20px; }
.change-line { line-height: 24px; word-break: break-word; }
</style>
