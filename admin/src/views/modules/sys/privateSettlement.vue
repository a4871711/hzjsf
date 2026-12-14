<template>
  <div class="settlement-page">
    <el-form :inline="true" size="small">
      <el-form-item :label="dateFilterLabel">
        <el-date-picker v-model="dateRange" type="daterange" value-format="yyyy-MM-dd" start-placeholder="开始日期" end-placeholder="结束日期" style="width:240px" />
      </el-form-item>
      <el-form-item v-if="isLessonDetailTab" label="上课时间">
        <el-date-picker v-model="classDateRange" type="daterange" value-format="yyyy-MM-dd" clearable start-placeholder="开始日期" end-placeholder="结束日期" style="width:240px" />
      </el-form-item>
      <el-form-item label="购买门店">
        <el-select v-model="filters.storeId" clearable filterable placeholder="全部门店" style="width:140px">
          <el-option v-for="item in stores" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item label="教练">
        <el-select v-model="filters.coachId" remote filterable clearable reserve-keyword :remote-method="searchCoaches" :loading="coachLoading" placeholder="姓名、绑定手机号或ID" style="width:190px">
          <el-option v-for="item in coaches" :key="item.id" :label="coachLabel(item)" :value="item.id" />
        </el-select>
      </el-form-item>
      <el-form-item><el-input v-model.trim="filters.memberPhone" clearable placeholder="会员手机号码" style="width:145px" /></el-form-item>
      <el-form-item><el-input v-model.trim="filters.productName" clearable placeholder="商品名称" style="width:140px" /></el-form-item>
      <el-form-item><el-input v-model.trim="filters.orderNo" clearable placeholder="订单编号" style="width:165px" /></el-form-item>
      <el-form-item v-if="isOrderTab" label="结算状态">
        <el-select v-model="filters.settlementStatus" clearable placeholder="全部状态" style="width:120px">
          <el-option label="结算中" value="结算中" />
          <el-option label="结算结束" value="结算结束" />
        </el-select>
      </el-form-item>
      <el-form-item v-if="isOrderTab" label="销售人">
        <el-input v-model.trim="filters.salesCoachName" clearable placeholder="销售人姓名或系统" style="width:145px" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="query">查询</el-button>
        <el-button @click="reset">重置</el-button>
        <el-button icon="el-icon-download" :loading="exporting" @click="exportReport">导出Excel</el-button>
      </el-form-item>
    </el-form>

    <el-alert type="info" :closable="false" show-icon class="notice" title="教练收入汇总与各结算明细按「结算时间」筛选（精准统计该时间段内实际产生的授课结算、销售结算与其它收入）；总订单页签按「购买日期」筛选订单并展示累计履约进度。" />
    <el-alert v-if="summary.legacyOrderCount" type="warning" :closable="false" show-icon class="notice" :title="'所选范围有 ' + summary.legacyOrderCount + ' 个历史订单尚未迁入新结算账，金额不代表已补算；请先核对历史账务。'" />
    <el-alert v-if="summaryReady && summary.monthlyGradePolicyConfigured === false && (activeTab === 'monthlyDetails' || activeTab === 'monthlyOrders')" type="warning" :closable="false" show-icon class="notice" title="包月未达标时的等级奖励口径尚未设置，相关周期保留待结；达标周期按课程分成加等级提成结算。" />
    <h3>教练收入汇总</h3>
    <el-table :data="summaryReady ? (summary.storeIncomeRows || []) : []" v-loading="summaryLoading" border size="small" max-height="360" style="margin-bottom:18px">
      <el-table-column prop="coachName" label="结算教练" min-width="120" />
      <el-table-column label="结算门店" min-width="140"><template slot-scope="scope">{{ scope.row.storeName || '未指定门店' }}</template></el-table-column>
      <el-table-column v-for="field in storeIncomeFields" :key="field.key" :label="field.label" min-width="130"><template slot-scope="scope">¥{{ money(scope.row[field.key]) }}</template></el-table-column>
    </el-table>
    <p class="dialog-note">收入汇总按结算时间和结算门店统计：授课与销售均按订单购买结算门店归属，其它收入按登记门店（销售退费计入销售结算）。历史无法确认归属的记录显示“未指定门店”。</p>
    <el-row :gutter="16" class="summary-row">
      <el-col :span="8"><div class="summary-card"><strong>{{ summaryReady ? (summary.totalLessons || 0) : '—' }}</strong><span>上课总量（节，按结算时间）</span></div></el-col>
      <el-col :span="8"><div class="summary-card"><strong>{{ summaryReady ? '¥' + money(summary.settledAmount) : '—' }}</strong><span>授课实际已结算金额（按结算时间）</span></div></el-col>
      <el-col :span="8"><div class="summary-card"><strong>{{ summaryReady ? '¥' + money(summary.remainingUnsettledAmount) : '—' }}</strong><span>剩余未结算总金额</span></div></el-col>
    </el-row>
    <p class="dialog-note">按节结算闭环：单节本金＝（结算金额−已消耗本金）÷剩余课时，已结算总金额＝已到账销售提成＋累计已消耗本金，未结算总金额＝结算金额−已结算总金额，课程分成＝单节本金×课程比例，等级提成＝单节本金×教练等级比例，课时增减或结算金额修改后自动重新均摊。包月本期结算金额＝订单结算金额（多周期拆分总和＝订单结算金额）。销售提成到账＝订单结算金额×实际配置比例。特殊节次套餐（含体验服务）按阶梯周期单节固定金额结算，有效期变更并入最后一个结算周期。</p>

    <el-tabs v-model="activeTab" @tab-click="changeTab">
      <el-tab-pane v-for="tab in tabs" :key="tab.value" :name="tab.value" :label="tab.label" />
    </el-tabs>
    <div v-if="activeTab === 'incomeAdjustments'" class="income-toolbar">
      <span>退费、违规、请假填写扣减金额；补贴为增加，其它可正可负。登记后计入教练收入与可提现余额。</span>
      <el-button v-if="checkBtn('sys:privateSettlement:income')" size="small" type="primary" @click="openIncome">新增其它收入</el-button>
    </div>
    <el-alert v-if="loadError" type="error" :closable="false" show-icon :title="loadError" />
    <r-table v-else :key="activeTab" :isSelection="false" :isHandle="false" :isPagination="true" :tableData="rows" :tableCols="columns" :tablePage="pagination" :loading="loading" rowKey="_rowKey" @refresh="loadPage" />

    <el-dialog :title="incomeForm.id ? '修改其它收入' : '新增其它收入'" :visible.sync="incomeVisible" width="570px" :close-on-click-modal="false">
      <el-form label-width="140px" size="small">
        <el-form-item label="结算门店" required>
          <el-select v-model="incomeForm.storeId" filterable :disabled="incomeLoading" placeholder="请选择结算门店" style="width:100%">
            <el-option v-for="item in stores" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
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
      <span slot="footer"><el-button :disabled="incomeLoading" @click="incomeVisible = false">取消</el-button><el-button type="primary" :loading="incomeLoading" @click="saveIncome">{{ incomeForm.id ? '保存修改' : '确认登记' }}</el-button></span>
    </el-dialog>
  </div>
</template>

<script>
import { collectReportRows, downloadReport } from '@/utils/private-report-export'

export default {
  data () {
    return {
      dateRange: [],
      classDateRange: [],
      exporting: false,
      exportCancelled: false,
      filters: {
        storeId: '',
        coachId: '',
        memberPhone: '',
        productName: '',
        orderNo: '',
        settlementStatus: '',
        salesCoachName: ''
      },
      stores: [],
      coaches: [],
      coachLoading: false,
      coachSeq: 0,
      requestSeq: 0,
      summarySeq: 0,
      activeTab: 'lessonDetails',
      tabs: [
        { value: 'lessonDetails', label: '按节结算明细' },
        { value: 'lessonOrders', label: '按节总订单' },
        { value: 'monthlyDetails', label: '包月/包多月结算明细' },
        { value: 'monthlyOrders', label: '包月/包多月总订单' },
        { value: 'specialLessonDetails', label: '特殊节次套餐结算明细' },
        { value: 'specialLessonOrders', label: '特殊节次套餐总订单' },
        { value: 'salesDetails', label: '销售提成明细' },
        { value: 'incomeAdjustments', label: '其它收入记录' }
      ],
      storeIncomeFields: [
        { key: 'lessonAmount', label: '授课结算金额' },
        { key: 'saleAmount', label: '销售结算金额' },
        { key: 'otherAmount', label: '其它收入' },
        { key: 'totalAmount', label: '结算总金额' }
      ],
      summary: {},
      rows: [],
      loading: false,
      summaryLoading: false,
      pagination: { offset: 1, limit: 10, page: 1, pageNum: 1, pageSize: 10, total: 0 },
      summaryReady: false,
      loadError: '',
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
    isOrderTab () {
      return this.activeTab === 'lessonOrders' || this.activeTab === 'monthlyOrders' || this.activeTab === 'specialLessonOrders'
    },
    isLessonDetailTab () {
      return this.activeTab === 'lessonDetails' || this.activeTab === 'specialLessonDetails'
    },
    dateFilterLabel () {
      return this.isOrderTab ? '购买日期' : '结算时间'
    },
    incomeNet () {
      const f = this.incomeForm
      return Number(f.subsidy || 0) + Number(f.otherAmount || 0) - Number(f.saleRefund || 0) - Number(f.violation || 0) - Number(f.leaveDeduction || 0)
    },
    columns () {
      const base = [
        { label: '订单编号', prop: 'orderNo', width: 190 },
        { label: '订单创建时间', prop: 'createdAt', width: 155 },
        { label: '购买时间', prop: 'purchaseAt', width: 155 },
        { label: '会员', prop: 'memberName', width: 110 },
        { label: '会员手机号码', prop: 'memberMobile', width: 125, formatter: row => row.memberMobile || '-' },
        { label: '会员类型', prop: 'memberType', width: 100 },
        { label: '服务类型', prop: 'serviceType', width: 90, formatter: row => ({ 1: '一对一', 2: '一对多' })[row.serviceType] || row.serviceType || '-' },
        { label: '购买商品', prop: 'productName', width: 160 },
        { label: '购买结算门店', prop: 'purchaseStoreName', width: 150 },
        { label: '账务口径', prop: 'settlementVersion', width: 135, formatter: row => Number(row.settlementVersion) === 0 ? '历史到账未重算' : '新结算规则' }
      ]
      const coach = [{ label: '结算教练', prop: 'coachName', width: 110 }, { label: '上课门店', prop: 'lessonStoreName', width: 140 }]
      const amount = (label, prop) => ({ label, prop, width: 125, formatter: row => row[prop] == null || row[prop] === '' ? (prop === 'actualAmount' ? '待结算' : '待确定') : '¥' + this.money(row[prop]) })
      const ended = { label: '结算状态', prop: 'settlementStatus', width: 115, formatter: row => this.statusText(row) }
      if (this.activeTab === 'lessonDetails') {
        return base.concat([
          amount('订单金额', 'paidAmount'),
          amount('结算金额', 'settlementAmount'),
          amount('未结算总金额', 'unsettledBasis'),
          amount('已结算总金额', 'settledBasisTotal')
        ], coach, [
          { label: '预约编号', prop: 'appointmentNo', width: 180 },
          { label: '预约时间', prop: 'appointmentAt', width: 155 },
          { label: '上课时间', prop: 'classAt', width: 155 },
          { label: '订单总课时', prop: 'totalLessons', width: 100 },
          { label: '本节后剩余课时', prop: 'remainingLessons', width: 115 },
          { label: '本次消耗课时', prop: 'usedLessons', width: 110 },
          { label: '课程分成金额', prop: 'courseAmount', width: 175, formatter: row => this.commissionText(row, 'course') },
          { label: '等级提成金额', prop: 'gradeAmount', width: 175, formatter: row => this.commissionText(row, 'grade') },
          amount('本次结算金额', 'actualAmount'),
          { label: '结算状态', prop: 'settlementStatus', width: 140 },
          { label: '结算时间', prop: 'settledAt', width: 155 }
        ])
      }
      if (this.activeTab === 'lessonOrders') {
        return base.concat([
          { label: '销售人', prop: 'salesCoachName', width: 110, formatter: row => row.salesCoachName || '系统' },
          amount('实付金额', 'paidAmount'),
          amount('结算金额', 'settlementAmount'),
          amount('退费金额', 'refundAmount'),
          { label: '总课时', prop: 'totalLessons', width: 90 },
          { label: '剩余课时', prop: 'remainingLessons', width: 90 },
          amount('已结算总金额', 'settledAmount'),
          amount('剩余未结算总金额', 'remainingUnsettledAmount'),
          ended
        ])
      }
      if (this.activeTab === 'monthlyDetails') {
        return base.concat([
          amount('本次实付', 'paidAmount')
        ], coach, [
          amount('本期结算金额', 'settlementBase'),
          { label: '结算周期', prop: 'cycleNo', width: 100, formatter: row => Number(row.cycleCount) > 0 ? row.cycleNo + '/' + row.cycleCount : '历史待核对' },
          { label: '消耗课时', prop: 'usedLessons', width: 90 },
          { label: '课程分成金额', prop: 'courseAmount', width: 175, formatter: row => this.commissionText(row, 'course') },
          { label: '等级提成金额', prop: 'gradeAmount', width: 175, formatter: row => this.commissionText(row, 'grade') },
          amount('系统计算金额', 'calculatedAmount'),
          amount('实际应结算金额', 'actualAmount'),
          { label: '结算时间', prop: 'settledAt', width: 155 }
        ])
      }
      if (this.activeTab === 'monthlyOrders') {
        return base.concat([
          { label: '销售人', prop: 'salesCoachName', width: 110, formatter: row => row.salesCoachName || '系统' },
          amount('实付金额', 'paidAmount'),
          amount('结算金额', 'settlementAmount'),
          amount('退费金额', 'refundAmount'),
          { label: '总天数', prop: 'totalDays', width: 90 },
          { label: '剩余天数', prop: 'remainingDays', width: 90 },
          { label: '已结/总周期', prop: 'settledCycles', width: 110, formatter: row => Number(row.cycleCount) > 0 ? row.settledCycles + '/' + row.cycleCount : Number(row.settlementVersion) === 0 ? '历史待核对' : '待开课' },
          amount('实际已结算金额', 'settledAmount'),
          amount('剩余未结算总金额', 'remainingUnsettledAmount'),
          ended
        ])
      }
      if (this.activeTab === 'specialLessonDetails') {
        return base.concat([
          amount('订单金额', 'paidAmount'),
          amount('结算金额', 'settlementAmount')
        ], coach, [
          { label: '预约编号', prop: 'appointmentNo', width: 180 },
          { label: '预约时间', prop: 'appointmentAt', width: 155 },
          { label: '上课时间', prop: 'classAt', width: 155 },
          { label: '所属结算周期', prop: 'cycleNo', width: 115, formatter: row => row.cycleNo ? ('第' + row.cycleNo + '周期') : '-' },
          { label: '周期内课序', prop: 'cycleLessonSeq', width: 105, formatter: row => row.cycleLessonSeq ? ('第' + row.cycleLessonSeq + '节') : '-' },
          { label: '订单总课时', prop: 'totalLessons', width: 100 },
          { label: '本节后剩余课时', prop: 'remainingLessons', width: 115 },
          { label: '本次消耗课时', prop: 'usedLessons', width: 110 },
          amount('本次结算金额', 'actualAmount'),
          { label: '结算状态', prop: 'settlementStatus', width: 140 },
          { label: '结算时间', prop: 'settledAt', width: 155 },
          { label: '说明', prop: 'remark', width: 260, formatter: row => row.remark || '-' }
        ])
      }
      if (this.activeTab === 'specialLessonOrders') {
        return base.concat([
          { label: '销售人', prop: 'salesCoachName', width: 110, formatter: row => row.salesCoachName || '系统' },
          amount('实付金额', 'paidAmount'),
          amount('结算金额', 'settlementAmount'),
          amount('退费金额', 'refundAmount'),
          { label: '总课时', prop: 'totalLessons', width: 90 },
          { label: '剩余课时', prop: 'remainingLessons', width: 90 },
          amount('已结算总金额', 'settledAmount'),
          ended
        ])
      }
      if (this.activeTab === 'salesDetails') {
        return base.concat([
          { label: '销售教练', prop: 'coachName', width: 110 },
          amount('本次实收金额', 'receivedAmount'),
          amount('结算金额', 'settlementAmount'),
          { label: '实际配置比例', prop: 'salesRate', width: 120, formatter: row => row.salesRate == null ? '待配置' : Number(row.salesRate) + '%' },
          amount('销售提成到账', 'actualAmount'),
          { label: '结算状态', prop: 'settlementStatus', width: 150 },
          { label: '收款记录时间', prop: 'receivedAt', width: 155 },
          { label: '结算时间', prop: 'settledAt', width: 155 },
          { label: '说明', prop: 'reason', width: 240 }
        ])
      }
      return [{ label: '教练', prop: 'coachName', width: 120 }, { label: '结算门店', prop: 'storeName', width: 140, formatter: row => row.storeName || '未指定门店' }].concat(
        this.incomeFields.map(field => amount(field.label, field.key)),
        [amount('本次净收入', 'netAmount'), { label: '操作账号', prop: 'operatorName', width: 120 }, { label: '新增时间', prop: 'createdAt', width: 155 }, { label: '备注', prop: 'remark', width: 200 },
          { label: '操作', type: 'button', fixed: 'right', width: 90, btnList: [{ label: '修改', type: 'primary', size: 'mini', isShow: row => !!row.id && this.checkBtn('sys:privateSettlement:income'), handle: row => this.editIncome(row) }] }]
      )
    }
  },
  mounted () {
    this.initDate()
    this.apis.store_list({ page: 1, limit: 999 }).then(res => {
      this.stores = ((res.page && res.page.list) || []).map(item => ({ value: item.storeAddrId, label: item.storeName }))
    }).catch(() => { this.stores = [] })
    this.query()
  },
  beforeDestroy () {
    this.exportCancelled = true
    this.requestSeq++
    this.summarySeq++
    this.coachSeq++
  },
  methods: {
    async exportReport () {
      if (this.exporting) return
      const params = this.params()
      if (!params.beginDate || !params.endDate) return this.$message.warning('请选择' + this.dateFilterLabel)
      const tab = this.activeTab
      const columns = this.columns.slice()
      const title = this.tabs.find(item => item.value === tab).label
      this.exporting = true
      try {
        const rows = await collectReportRows(p => this.apis['privateSettlement_' + tab](p), params, () => this.exportCancelled)
        if (!rows.length) return this.$message.warning('当前筛选条件下没有可导出的数据')
        if (!this.exportCancelled) await downloadReport(columns, rows, '教练结算-' + title + '-' + params.beginDate + '_' + params.endDate)
      } catch (e) {
        if (!this.exportCancelled) this.$message.error(e.message || '导出失败，请重试')
      } finally { this.exporting = false }
    },
    initDate () {
      const today = new Date()
      const start = new Date(today.getTime() - 29 * 24 * 3600 * 1000)
      this.dateRange = [this.parseTime(start, '{y}-{m}-{d}'), this.parseTime(today, '{y}-{m}-{d}')]
    },
    money (value) {
      const amount = Number(value || 0)
      return Number.isFinite(amount) ? amount.toFixed(2) : '0.00'
    },
    commissionText (row, type) {
      const value = row[type + 'Amount']
      if (row.commissionBreakdown === 'gradeOnly' && type === 'course') return '历史未计提（待核对）'
      if (value == null || value === '') return row.commissionBreakdown === 'pending' ? '待结算' : '历史未拆分（待核对）'
      const rate = row[type + 'Rate']
      const note = rate == null || rate === '' ? (type === 'course' ? '固定课时费' : '') : Number(rate) + '%'
      return '¥' + this.money(value) + (note ? '（' + note + '）' : '')
    },
    statusText (row) {
      if (row.legacy || row.settlementStatus === 'legacy') return '历史待核对'
      if (row.settlementStatus === '结算结束' || row.settlementStatus === 'closed' || Number(row.settlementStatus) === 1) return '结算结束'
      return row.settlementStatus === '结算中' ? row.settlementStatus : '结算中'
    },
    params () {
      const classRange = this.classDateRange || []
      const payload = Object.assign({}, this.filters, {
        beginDate: (this.dateRange || [])[0] || '',
        endDate: (this.dateRange || [])[1] || '',
        page: this.pagination.offset,
        limit: this.pagination.limit
      })
      if (this.isLessonDetailTab && classRange[0] && classRange[1]) {
        payload.classBeginDate = classRange[0]
        payload.classEndDate = classRange[1]
      }
      if (!this.isOrderTab) {
        delete payload.settlementStatus
        delete payload.salesCoachName
      }
      return payload
    },
    reset () {
      this.initDate()
      this.classDateRange = []
      this.filters = {
        storeId: '',
        coachId: '',
        memberPhone: '',
        productName: '',
        orderNo: '',
        settlementStatus: '',
        salesCoachName: ''
      }
      this.query()
    },
    query () {
      this.pagination.offset = 1
      this.pagination.page = 1
      this.pagination.pageNum = 1
      this.loadSummary()
      this.loadPage()
    },
    changeTab () {
      this.rows = []
      this.pagination.offset = 1
      this.pagination.page = 1
      this.pagination.pageNum = 1
      this.loadPage()
    },
    async loadSummary () {
      const seq = ++this.summarySeq
      const params = this.params()
      this.summaryLoading = true
      this.summaryReady = false
      try {
        const res = await this.apis.privateSettlement_summary(params)
        if (seq !== this.summarySeq) return
        if (!res || !res.summary) throw new Error('汇总数据返回异常')
        this.summary = res.summary
        this.summaryReady = true
      } catch (e) {
        if (seq === this.summarySeq) {
          this.summary = {}
          this.summaryReady = false
        }
      } finally {
        if (seq === this.summarySeq) this.summaryLoading = false
      }
    },
    async loadPage (page) {
      if (page && page.page) this.pagination.offset = page.page
      if (page && page.limit) this.pagination.limit = page.limit
      this.pagination.page = this.pagination.offset
      this.pagination.pageNum = this.pagination.offset
      this.pagination.pageSize = this.pagination.limit
      const seq = ++this.requestSeq
      const params = this.params()
      const tab = this.activeTab
      this.loading = true
      this.loadError = ''
      try {
        const res = await this.apis['privateSettlement_' + tab](params)
        if (seq !== this.requestSeq) return
        if (!res || !res.page) throw new Error('结算数据返回异常，请重新登录后查询')
        // 历史包月/按节行 id 为 NULL，r-table 默认按 id 作 row-key 会让翻页时表格行错乱、遮罩一直转圈；改用前端唯一 key
        const keyPrefix = tab + '-' + this.pagination.offset + '-'
        this.rows = ((res.page && res.page.list) || []).map((row, index) => Object.assign({ _rowKey: keyPrefix + index }, row))
        this.pagination.total = (res.page && res.page.totalCount) || 0
      } catch (e) {
        if (seq === this.requestSeq) {
          this.rows = []
          this.pagination.total = 0
          this.loadError = '结算数据加载失败，请重新登录或重试查询；当前金额尚未取得。'
        }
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
    openIncome () {
      // 同一表单失败重试保留 requestNo；仅打开新表单时生成，避免重复登记收入。
      this.incomeForm = { storeId: this.filters.storeId || '', coachId: this.filters.coachId || '', saleRefund: '', subsidy: '', violation: '', leaveDeduction: '', otherAmount: '', remark: '', requestNo: 'PTI_' + Date.now().toString(36) + '_' + Math.random().toString(36).slice(2, 14) }
      this.incomeVisible = true
    },
    editIncome (row) {
      this.coachSeq++
      this.coachLoading = false
      this.coaches = [{ id: row.coachId, coachName: row.coachName }]
      this.incomeForm = { id: row.id, expectedVersion: row.version, storeId: row.storeId || '', coachId: row.coachId, remark: row.remark, requestNo: 'PTI_' + Date.now().toString(36) + '_' + Math.random().toString(36).slice(2, 14) }
      this.incomeFields.forEach(field => { this.$set(this.incomeForm, field.key, this.money(row[field.key])) })
      this.incomeVisible = true
    },
    async saveIncome () {
      if (this.incomeLoading) return
      if (!this.incomeForm.storeId) return this.$message.warning('请选择结算门店')
      if (!this.incomeForm.coachId) return this.$message.warning('请选择教练')
      if (!this.incomeForm.remark) return this.$message.warning('请填写登记备注')
      const payload = Object.assign({}, this.incomeForm)
      for (const field of this.incomeFields) {
        const value = String(payload[field.key] || '0')
        const valid = field.key === 'otherAmount' ? /^-?\d+(\.\d{1,2})?$/ : /^\d+(\.\d{1,2})?$/
        if (!valid.test(value) || !Number.isFinite(Number(value))) return this.$message.warning(field.label + '金额格式不正确')
        payload[field.key] = value
      }
      if (!payload.id && !this.incomeFields.some(field => Number(payload[field.key]) !== 0)) return this.$message.warning('请至少填写一项非零金额')
      this.incomeLoading = true
      try {
        await this.apis.privateSettlement_saveIncomeAdjustment(payload)
        this.$message.success(payload.id ? '收入记录已修改，差额已同步' : '收入登记已保存')
        this.incomeVisible = false
        this.loadSummary()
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
