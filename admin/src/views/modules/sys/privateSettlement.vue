<template>
  <div class="settlement-page">
    <el-form :inline="true" size="small">
      <el-form-item label="购买日期">
        <el-date-picker v-model="dateRange" type="daterange" value-format="yyyy-MM-dd" start-placeholder="开始日期" end-placeholder="结束日期" style="width:250px" />
      </el-form-item>
      <el-form-item label="购买门店">
        <el-select v-model="filters.storeId" clearable filterable placeholder="全部门店" style="width:150px">
          <el-option v-for="item in stores" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="教练">
        <el-select v-model="filters.coachId" remote filterable clearable reserve-keyword :remote-method="searchCoaches" :loading="coachLoading" placeholder="姓名、绑定手机号或ID" style="width:210px">
          <el-option v-for="item in coaches" :key="item.id" :label="coachLabel(item)" :value="item.id" />
        </el-select>
      </el-form-item>
      <el-form-item><el-input v-model.trim="filters.productName" placeholder="商品名称" style="width:150px" /></el-form-item>
      <el-form-item><el-input v-model.trim="filters.orderNo" placeholder="订单编号" style="width:180px" /></el-form-item>
      <el-form-item><el-button type="primary" @click="query">查询</el-button><el-button @click="reset">重置</el-button></el-form-item>
    </el-form>

    <el-alert type="info" :closable="false" show-icon class="notice" title="结算报表按购买日期筛选订单，展示所选订单截至当前的累计上课与结算；结算明细也沿用购买日期。其它收入按登记日期筛选。" />
    <el-alert v-if="summary.legacyOrderCount" type="warning" :closable="false" show-icon class="notice" :title="'所选范围有 ' + summary.legacyOrderCount + ' 个历史订单尚未迁入新结算账，金额不代表已补算；请先核对历史账务。'" />
    <el-row :gutter="16" class="summary-row">
      <el-col :span="8"><div class="summary-card"><strong>{{ summary.totalLessons || 0 }}</strong><span>上课总量（节）</span></div></el-col>
      <el-col :span="8"><div class="summary-card"><strong>¥{{ money(summary.settledAmount) }}</strong><span>实际已结算金额</span></div></el-col>
      <el-col :span="8"><div class="summary-card"><strong>{{ summary.unsettledUnknownCount ? '待确定' : '¥' + money(summary.unsettledAmount) }}</strong><span>预计未结算金额<span v-if="summary.unsettledUnknownCount">（{{ summary.unsettledUnknownCount }} 单待确定）</span></span></div></el-col>
    </el-row>
    <p class="dialog-note">预计未结算金额按当前权益绑定教练等级、剩余课时或周期估算；未来授课教练与上课量变化后，以实际结算为准。缺少配置时显示待确定。</p>

    <el-tabs v-model="activeTab" @tab-click="changeTab">
      <el-tab-pane v-for="tab in tabs" :key="tab.value" :name="tab.value" :label="tab.label" />
    </el-tabs>
    <div v-if="activeTab === 'incomeAdjustments'" class="income-toolbar">
      <span>退费、违规、请假填写扣减金额；补贴为增加，其它可正可负。登记后计入教练收入与可提现余额。</span>
      <el-button v-if="isAuth('sys:privateSettlement:income')" size="small" type="primary" @click="openIncome">新增其它收入</el-button>
    </div>
    <r-table :key="activeTab" :isSelection="false" :isHandle="false" :isPagination="true" :tableData="rows" :tableCols="columns" :tablePage="pagination" :loading="loading" @refresh="loadPage" />

    <el-dialog title="调整实际应结算金额" :visible.sync="adjustVisible" width="520px" :close-on-click-modal="false">
      <el-form v-if="adjustForm" label-width="140px" size="small">
        <el-form-item label="结算教练">{{ adjustForm.coachName || '-' }}</el-form-item>
        <el-form-item label="订单编号">{{ adjustForm.orderNo }}</el-form-item>
        <el-form-item label="系统计算金额">¥{{ money(adjustForm.calculatedAmount) }}</el-form-item>
        <el-form-item label="实际应结算金额" required><el-input v-model.trim="adjustForm.actualAmount" :disabled="adjustLoading" /></el-form-item>
        <el-form-item label="调整原因" required><el-input v-model.trim="adjustForm.remark" type="textarea" :rows="3" maxlength="200" :disabled="adjustLoading" /></el-form-item>
        <div class="dialog-note">金额可为 0，不能超过系统计算金额；调整会同步教练账本，并记录操作账号。</div>
      </el-form>
      <span slot="footer"><el-button :disabled="adjustLoading" @click="adjustVisible = false">取消</el-button><el-button type="primary" :loading="adjustLoading" @click="saveActual">保存调整</el-button></span>
    </el-dialog>

    <el-dialog title="新增其它收入" :visible.sync="incomeVisible" width="570px" :close-on-click-modal="false">
      <el-form label-width="140px" size="small">
        <el-form-item label="教练" required>
          <el-select v-model="incomeForm.coachId" remote filterable reserve-keyword :remote-method="searchCoaches" :loading="coachLoading" :disabled="incomeLoading" placeholder="姓名、绑定手机号或ID" style="width:100%">
            <el-option v-for="item in coaches" :key="item.id" :label="coachLabel(item)" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-for="field in incomeFields" :key="field.key" :label="field.label">
          <el-input v-model.trim="incomeForm[field.key]" :disabled="incomeLoading" :placeholder="field.key === 'otherAmount' ? '可正可负，最多两位小数' : '填写正数金额，最多两位小数'"><template slot="prepend">¥</template></el-input>
        </el-form-item>
        <el-form-item label="备注" required><el-input v-model.trim="incomeForm.remark" :disabled="incomeLoading" type="textarea" :rows="2" maxlength="200" /></el-form-item>
        <el-form-item label="本次净收入"><strong :class="{ deduction: incomeNet < 0 }">¥{{ money(incomeNet) }}</strong></el-form-item>
      </el-form>
      <span slot="footer"><el-button :disabled="incomeLoading" @click="incomeVisible = false">取消</el-button><el-button type="primary" :loading="incomeLoading" @click="saveIncome">确认登记</el-button></span>
    </el-dialog>
  </div>
</template>

<script>
export default {
  data () {
    return {
      dateRange: [],
      filters: { storeId: '', coachId: '', productName: '', orderNo: '' },
      stores: [],
      coaches: [],
      coachLoading: false,
      coachSeq: 0,
      requestSeq: 0,
      activeTab: 'lessonDetails',
      tabs: [
        { value: 'lessonDetails', label: '按节结算明细' },
        { value: 'lessonOrders', label: '按节总订单' },
        { value: 'monthlyDetails', label: '包月/包多月结算明细' },
        { value: 'monthlyOrders', label: '包月/包多月总订单' },
        { value: 'incomeAdjustments', label: '其它收入记录' }
      ],
      summary: {},
      rows: [],
      loading: false,
      pagination: { offset: 1, limit: 10, pageNum: 1, pageSize: 10, total: 0 },
      adjustVisible: false,
      adjustLoading: false,
      adjustForm: null,
      incomeVisible: false,
      incomeLoading: false,
      incomeForm: {},
      incomeFields: [
        { key: 'saleRefund', label: '销售提成退费（扣）' },
        { key: 'subsidy', label: '补贴（加）' },
        { key: 'violation', label: '违规（扣）' },
        { key: 'leaveDeduction', label: '请假（扣）' },
        { key: 'otherAmount', label: '其它' }
      ]
    }
  },
  computed: {
    incomeNet () {
      const f = this.incomeForm
      return Number(f.subsidy || 0) + Number(f.otherAmount || 0) - Number(f.saleRefund || 0) - Number(f.violation || 0) - Number(f.leaveDeduction || 0)
    },
    columns () {
      const base = [
        { label: '订单编号', prop: 'orderNo', width: 190 },
        { label: '购买时间', prop: 'purchaseAt', width: 155 },
        { label: '会员', prop: 'memberName', width: 110 },
        { label: '会员类型', prop: 'memberType', width: 120 },
        { label: '服务类型', prop: 'serviceType', width: 90, formatter: row => ({ 1: '一对一', 2: '一对多' })[row.serviceType] || row.serviceType || '-' },
        { label: '购买商品', prop: 'productName', width: 160 },
        { label: '购买结算门店', prop: 'purchaseStoreName', width: 150 },
        { label: '账务口径', prop: 'settlementVersion', width: 135, formatter: row => Number(row.settlementVersion) === 0 ? '历史到账未重算' : '新结算规则' }
      ]
      const coach = [{ label: '结算教练', prop: 'coachName', width: 110 }, { label: '上课门店', prop: 'lessonStoreName', width: 140 }]
      const amount = (label, prop) => ({ label, prop, width: 125, formatter: row => row[prop] == null ? (prop === 'actualAmount' ? '待结算' : '待确定') : '¥' + this.money(row[prop]) })
      const ended = { label: '结算状态', prop: 'settlementStatus', width: 115, formatter: row => this.statusText(row) }
      if (this.activeTab === 'lessonDetails') {
        return base.concat(coach, [
          { label: '预约编号', prop: 'appointmentNo', width: 180 },
          { label: '预约时间', prop: 'appointmentAt', width: 155 },
          { label: '上课时间', prop: 'classAt', width: 155 },
          { label: '订单总课时', prop: 'totalLessons', width: 100 },
          { label: '剩余课时', prop: 'remainingLessons', width: 90 },
          { label: '本次消耗课时', prop: 'usedLessons', width: 110 },
          amount('本次结算金额', 'actualAmount'),
          { label: '结算状态', prop: 'settlementStatus', width: 140 },
          { label: '结算时间', prop: 'settledAt', width: 155 }
        ])
      }
      if (this.activeTab === 'lessonOrders') {
        return base.concat([
          amount('实付金额', 'paidAmount'), amount('退费金额', 'refundAmount'),
          { label: '总课时', prop: 'totalLessons', width: 90 }, { label: '剩余课时', prop: 'remainingLessons', width: 90 },
          amount('已结算总金额', 'settledAmount'), amount('预计未结算金额', 'unsettledAmount'), ended
        ])
      }
      if (this.activeTab === 'monthlyDetails') {
        return base.concat(coach, [
          amount('本期结算基数', 'settlementBase'),
          { label: '结算周期', prop: 'cycleNo', width: 100, formatter: row => Number(row.cycleCount) > 0 ? row.cycleNo + '/' + row.cycleCount : '历史待核对' },
          { label: '消耗课时', prop: 'usedLessons', width: 90 },
          { label: '等级比例', prop: 'gradeRate', width: 100, formatter: row => row.gradeRate == null ? '待确定' : row.gradeRate + '%' },
          amount('系统计算金额', 'calculatedAmount'), amount('实际应结算金额', 'actualAmount'),
          { label: '结算时间', prop: 'settledAt', width: 155 },
          { label: '调整账号', prop: 'adjustedByName', width: 120 }, { label: '调整时间', prop: 'adjustedAt', width: 155 },
          { label: '调整原因', prop: 'remark', width: 170 },
          { label: '操作', type: 'button', fixed: 'right', width: 110, btnList: [{ label: '调整金额', type: 'primary', size: 'mini', isShow: row => !!row.id && this.isAuth('sys:privateSettlement:update'), handle: row => this.openActual(row) }] }
        ])
      }
      if (this.activeTab === 'monthlyOrders') {
        return base.concat([
          amount('实付金额', 'paidAmount'), amount('退费金额', 'refundAmount'),
          { label: '总天数', prop: 'totalDays', width: 90 }, { label: '剩余天数', prop: 'remainingDays', width: 90 },
          { label: '已结/总周期', prop: 'settledCycles', width: 110, formatter: row => Number(row.cycleCount) > 0 ? row.settledCycles + '/' + row.cycleCount : Number(row.settlementVersion) === 0 ? '历史待核对' : '待开课' },
          amount('实际已结算金额', 'settledAmount'), amount('预计未结算金额', 'unsettledAmount'), ended
        ])
      }
      return [{ label: '教练', prop: 'coachName', width: 120 }].concat(
        this.incomeFields.map(field => amount(field.label, field.key)),
        [amount('本次净收入', 'netAmount'), { label: '操作账号', prop: 'operatorName', width: 120 }, { label: '新增时间', prop: 'createdAt', width: 155 }, { label: '备注', prop: 'remark', width: 200 }]
      )
    }
  },
  mounted () {
    this.apis.store_list({ page: 1, limit: 999 }).then(res => {
      this.stores = ((res.page && res.page.list) || []).map(item => ({ value: item.storeAddrId, label: item.storeName }))
    }).catch(() => { this.stores = [] })
    this.query()
  },
  beforeDestroy () {
    this.requestSeq++
    this.coachSeq++
  },
  methods: {
    money (value) {
      const amount = Number(value || 0)
      return Number.isFinite(amount) ? amount.toFixed(2) : '0.00'
    },
    statusText (row) {
      if (row.legacy || row.settlementStatus === 'legacy') return '历史待核对'
      if (row.settlementStatus === '结算结束' || row.settlementStatus === 'closed' || Number(row.settlementStatus) === 1) return '结算结束'
      return row.settlementStatus === '结算中' ? row.settlementStatus : '结算中'
    },
    params () {
      return Object.assign({}, this.filters, { beginDate: (this.dateRange || [])[0] || '', endDate: (this.dateRange || [])[1] || '', page: this.pagination.offset, limit: this.pagination.limit })
    },
    reset () {
      this.dateRange = []
      this.filters = { storeId: '', coachId: '', productName: '', orderNo: '' }
      this.query()
    },
    query () {
      this.pagination.offset = 1
      this.pagination.pageNum = 1
      this.loadPage()
    },
    changeTab () {
      this.rows = []
      this.query()
    },
    async loadPage (page) {
      if (page && page.page) this.pagination.offset = page.page
      this.pagination.pageNum = this.pagination.offset
      this.pagination.pageSize = this.pagination.limit
      const seq = ++this.requestSeq
      const params = this.params()
      const tab = this.activeTab
      this.loading = true
      try {
        const results = await Promise.all([this.apis.privateSettlement_summary(params), this.apis['privateSettlement_' + tab](params)])
        if (seq !== this.requestSeq) return
        this.summary = results[0].summary || {}
        this.rows = (results[1].page && results[1].page.list) || []
        this.pagination.total = (results[1].page && results[1].page.totalCount) || 0
      } catch (e) {
        if (seq === this.requestSeq) { this.rows = []; this.summary = {}; this.pagination.total = 0 }
      } finally {
        if (seq === this.requestSeq) this.loading = false
      }
    },
    coachLabel (item) {
      return (item.coachName || '-') + (item.boundMobile ? ' ' + item.boundMobile : '') + '（' + item.id + '）'
    },
    async searchCoaches (keyword) {
      const seq = ++this.coachSeq
      if (!String(keyword || '').trim()) { this.coachLoading = false; return }
      this.coachLoading = true
      try {
        const res = await this.apis.privateSettlement_coachOptions({ keyword: keyword.trim() })
        if (seq === this.coachSeq) this.coaches = res.list || []
      } catch (e) {
        if (seq === this.coachSeq) this.coaches = []
      } finally {
        if (seq === this.coachSeq) this.coachLoading = false
      }
    },
    openActual (row) {
      this.adjustForm = Object.assign({}, row, { expectedActualAmount: row.actualAmount, actualAmount: this.money(row.actualAmount), remark: '' })
      this.adjustVisible = true
    },
    async saveActual () {
      if (this.adjustLoading || !this.adjustForm) return
      const form = this.adjustForm
      if (!/^\d+(\.\d{1,2})?$/.test(String(form.actualAmount)) || Number(form.actualAmount) > Number(form.calculatedAmount)) {
        return this.$message.warning('实际金额须为非负数，最多两位小数，且不能超过系统计算金额')
      }
      if (!form.remark) return this.$message.warning('请填写调整原因')
      this.adjustLoading = true
      try {
        await this.apis.privateSettlement_adjustActual({ id: form.id, actualAmount: form.actualAmount, expectedActualAmount: form.expectedActualAmount, remark: form.remark })
        this.$message.success('实际结算金额已调整')
        this.adjustVisible = false
        this.loadPage()
      } catch (e) {
        this.$message.error((e && (e.msg || e.message)) || '调整未完成，请刷新核对后重试')
      } finally {
        this.adjustLoading = false
      }
    },
    openIncome () {
      // 同一表单失败重试保留 requestNo；仅打开新表单时生成，避免重复登记收入。
      this.incomeForm = { coachId: this.filters.coachId || '', saleRefund: '', subsidy: '', violation: '', leaveDeduction: '', otherAmount: '', remark: '', requestNo: 'PTI_' + Date.now().toString(36) + '_' + Math.random().toString(36).slice(2, 14) }
      this.incomeVisible = true
    },
    async saveIncome () {
      if (this.incomeLoading) return
      if (!this.incomeForm.coachId) return this.$message.warning('请选择教练')
      if (!this.incomeForm.remark) return this.$message.warning('请填写登记备注')
      const payload = Object.assign({}, this.incomeForm)
      for (const field of this.incomeFields) {
        const value = String(payload[field.key] || '0')
        const valid = field.key === 'otherAmount' ? /^-?\d+(\.\d{1,2})?$/ : /^\d+(\.\d{1,2})?$/
        if (!valid.test(value) || !Number.isFinite(Number(value))) return this.$message.warning(field.label + '金额格式不正确')
        payload[field.key] = value
      }
      if (!this.incomeFields.some(field => Number(payload[field.key]) !== 0)) return this.$message.warning('请至少填写一项非零金额')
      this.incomeLoading = true
      try {
        await this.apis.privateSettlement_saveIncomeAdjustment(payload)
        this.$message.success('收入登记已保存')
        this.incomeVisible = false
        this.loadPage()
      } catch (e) {
        this.$message.error((e && (e.msg || e.message)) || '登记结果未确认，可在当前表单重试')
      } finally {
        this.incomeLoading = false
      }
    }
  }
}
</script>

<style scoped>
.notice { margin-bottom: 12px; }
.summary-row { margin: 18px 0; }
.summary-card { padding: 20px; border-radius: 6px; background: #f5f7fa; }
.summary-card strong { display: block; margin-bottom: 9px; font-size: 26px; color: #303133; }
.summary-card span, .dialog-note { color: #909399; font-size: 13px; }
.income-toolbar { display: flex; justify-content: space-between; gap: 18px; align-items: center; margin-bottom: 14px; color: #909399; font-size: 13px; }
.deduction { color: #f56c6c; }
</style>
