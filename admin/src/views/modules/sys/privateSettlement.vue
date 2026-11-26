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
      <el-form-item><el-button type="primary" @click="query">查询</el-button><el-button @click="reset">重置</el-button><el-button icon="el-icon-download" :loading="exporting" @click="exportReport">导出Excel</el-button></el-form-item>
    </el-form>

    <el-alert type="info" :closable="false" show-icon class="notice" title="结算报表按购买日期筛选订单，展示所选订单截至当前的累计上课与结算；结算明细也沿用购买日期。其它收入按登记日期筛选。" />
    <el-alert v-if="summary.legacyOrderCount" type="warning" :closable="false" show-icon class="notice" :title="'所选范围有 ' + summary.legacyOrderCount + ' 个历史订单尚未迁入新结算账，金额不代表已补算；请先核对历史账务。'" />
    <el-alert v-if="summaryReady && summary.monthlyGradePolicyConfigured === false && (activeTab === 'monthlyDetails' || activeTab === 'monthlyOrders')" type="warning" :closable="false" show-icon class="notice" title="包月未达标时的等级奖励口径尚未设置，相关周期保留待结；达标周期按课程分成加等级提成结算。" />
    <h3>教练收入汇总</h3>
    <el-table :data="summaryReady ? (summary.storeIncomeRows || []) : []" v-loading="loading" border size="small" max-height="360" style="margin-bottom:18px">
      <el-table-column prop="coachName" label="结算教练" min-width="120" />
      <el-table-column label="结算门店" min-width="140"><template slot-scope="scope">{{ scope.row.storeName || '未指定门店' }}</template></el-table-column>
      <el-table-column v-for="field in storeIncomeFields" :key="field.key" :label="field.label" min-width="130"><template slot-scope="scope">¥{{ money(scope.row[field.key]) }}</template></el-table-column>
    </el-table>
    <p class="dialog-note">收入汇总按结算门店筛选：授课按实际上课/结算门店，销售按购买门店，其它收入按登记门店（销售退费计入销售结算）。历史无法确认归属的记录显示“未指定门店”。订单类明细仍按购买门店筛选。</p>
    <el-row :gutter="16" class="summary-row">
      <el-col :span="8"><div class="summary-card"><strong>{{ summaryReady ? (summary.totalLessons || 0) : '—' }}</strong><span>上课总量（节）</span></div></el-col>
      <el-col :span="8"><div class="summary-card"><strong>{{ summaryReady ? '¥' + money(summary.settledAmount) : '—' }}</strong><span>授课实际已结算金额</span></div></el-col>
      <el-col :span="8"><div class="summary-card"><strong>{{ summaryReady ? '约 ¥' + money(summary.unsettledAmount) : '—' }}</strong><span>预计未结算金额<span v-if="summary.unsettledUnknownCount">（另有 {{ summary.unsettledUnknownCount }} 单暂无法估算）</span></span></div></el-col>
    </el-row>
    <p class="dialog-note">按节结算金额＝课程分成金额＋等级提成金额，两项比例相加（如40%＋1%＝41%）。按节未结算金额按当前绑定教练在购买门店的课程规则、等级和剩余课时估算，实际结算按上课门店匹配规则。包月订单按达标后“课程比例＋等级比例”预估，基数为最新实收减已关周期基数；未开课按整单实付估算。未绑定教练或缺少等级时显示暂无法估算。未达标周期仅按固定课时费结算，不计等级奖励。原始到账流水保留，历史补差追加审计与差额流水；已补差记录展示修正后金额并计入收入和余额。未计提或缺少配置的记录请在“历史补差 / 待结核对”中处理。预估仅供参考，缺少配置的订单不计入预估合计。</p>

    <div v-if="checkBtn('sys:privateSettlement:repair')" class="income-toolbar">
      <span>补差按有效课程规则与可用历史快照预览；包月缺少原等级快照时按当前等级核对。原到账流水保留，补差同步收入与余额。</span>
      <el-button size="small" :loading="repairLoading" @click="previewRepairs">历史补差 / 待结核对</el-button>
    </div>
    <el-tabs v-model="activeTab" @tab-click="changeTab">
      <el-tab-pane v-for="tab in tabs" :key="tab.value" :name="tab.value" :label="tab.label" />
    </el-tabs>
    <div v-if="activeTab === 'incomeAdjustments'" class="income-toolbar">
      <span>退费、违规、请假填写扣减金额；补贴为增加，其它可正可负。登记后计入教练收入与可提现余额。</span>
      <el-button v-if="checkBtn('sys:privateSettlement:income')" size="small" type="primary" @click="openIncome">新增其它收入</el-button>
    </div>
    <el-alert v-if="loadError" type="error" :closable="false" show-icon :title="loadError" />
    <r-table v-else :key="activeTab" :isSelection="false" :isHandle="false" :isPagination="true" :tableData="rows" :tableCols="columns" :tablePage="pagination" :loading="loading" @refresh="loadPage" />

    <el-dialog title="历史补差与待结核对" :visible.sync="repairVisible" width="1180px" :close-on-click-modal="false">
      <p class="dialog-note">按当前购买日期、门店及教练筛选预览，最多各200条课程和销售待结记录。配置不全的记录不会按0元补发；配置或金额变化后必须重新预览。逐笔补差保留完整审计并防止重复执行。</p>
      <el-table :data="repairRows" size="small" border v-loading="repairLoading">
        <el-table-column prop="orderNo" label="订单编号" min-width="180" />
        <el-table-column prop="productName" label="课程" min-width="130" />
        <el-table-column prop="coachName" label="教练" width="100" />
        <el-table-column prop="storeName" label="规则门店" width="110" />
        <el-table-column label="类型" width="90"><template slot-scope="s">{{ Number(s.row.targetType) === 2 ? '销售补结' : Number(s.row.settlementType) === 2 ? '包月补差' : '按节补差' }}</template></el-table-column>
        <el-table-column label="原到账" width="100"><template slot-scope="s">{{ repairMoney(s.row.actualAmount) }}</template></el-table-column>
        <el-table-column label="课程/销售分成" width="115"><template slot-scope="s">{{ repairMoney(s.row.courseAmount) }}</template></el-table-column>
        <el-table-column label="等级提成" width="100"><template slot-scope="s">{{ Number(s.row.targetType) === 2 ? '—' : repairMoney(s.row.gradeAmount) }}</template></el-table-column>
        <el-table-column label="补后到账" width="100"><template slot-scope="s">{{ repairMoney(s.row.targetActualAmount) }}</template></el-table-column>
        <el-table-column label="本次差额" width="100"><template slot-scope="s">{{ repairMoney(s.row.differenceAmount) }}</template></el-table-column>
        <el-table-column label="核对结果" min-width="210"><template slot-scope="s">{{ s.row.status === 'ready' ? '可执行（按预览规则）' : s.row.reason }}</template></el-table-column>
        <el-table-column prop="basisPolicy" label="计算依据" min-width="210" show-overflow-tooltip />
        <el-table-column label="操作" fixed="right" width="100"><template slot-scope="s"><el-button type="text" :disabled="s.row.status !== 'ready' || repairBusy" @click="applyRepair(s.row)">执行补差</el-button></template></el-table-column>
      </el-table>
      <span slot="footer"><el-button :disabled="repairBusy" @click="repairVisible = false">关闭</el-button></span>
    </el-dialog>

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
      exporting: false,
      exportCancelled: false,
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
        { value: 'salesDetails', label: '销售提成明细' },
        { value: 'incomeAdjustments', label: '其它收入记录' }
      ],
      storeIncomeFields: [{ key: 'lessonAmount', label: '授课结算金额' }, { key: 'saleAmount', label: '销售结算金额' }, { key: 'otherAmount', label: '其它收入' }, { key: 'totalAmount', label: '结算总金额' }],
      summary: {},
      rows: [],
      loading: false,
      pagination: { offset: 1, limit: 10, pageNum: 1, pageSize: 10, total: 0 },
      adjustVisible: false,
      adjustLoading: false,
      adjustForm: null,
      repairVisible: false,
      repairRows: [],
      repairLoading: false,
      repairBusy: false,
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
      const amount = (label, prop) => ({ label, prop, width: 125, formatter: row => row[prop] == null || row[prop] === '' ? (prop === 'actualAmount' ? '待结算' : '待确定') : '¥' + this.money(row[prop]) })
      const ended = { label: '结算状态', prop: 'settlementStatus', width: 115, formatter: row => this.statusText(row) }
      if (this.activeTab === 'lessonDetails') {
        return base.concat(coach, [
          { label: '预约编号', prop: 'appointmentNo', width: 180 },
          { label: '预约时间', prop: 'appointmentAt', width: 155 },
          { label: '上课时间', prop: 'classAt', width: 155 },
          { label: '订单总课时', prop: 'totalLessons', width: 100 },
          { label: '剩余课时', prop: 'remainingLessons', width: 90 },
          { label: '本次消耗课时', prop: 'usedLessons', width: 110 },
          { label: '课程分成金额', prop: 'courseAmount', width: 175, formatter: row => this.commissionText(row, 'course') },
          { label: '等级提成金额', prop: 'gradeAmount', width: 175, formatter: row => this.commissionText(row, 'grade') },
          amount('本次结算金额', 'actualAmount'),
          { label: '结算状态', prop: 'settlementStatus', width: 140 },
          { label: '结算时间', prop: 'settledAt', width: 155 },
          { label: '补差时间', prop: 'repairedAt', width: 155 }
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
          { label: '课程分成金额', prop: 'courseAmount', width: 175, formatter: row => this.commissionText(row, 'course') },
          { label: '等级提成金额', prop: 'gradeAmount', width: 175, formatter: row => this.commissionText(row, 'grade') },
          amount('系统计算金额', 'calculatedAmount'), amount('实际应结算金额', 'actualAmount'),
          { label: '结算时间', prop: 'settledAt', width: 155 },
          { label: '调整账号', prop: 'adjustedByName', width: 120 }, { label: '调整时间', prop: 'adjustedAt', width: 155 },
          { label: '调整原因', prop: 'remark', width: 170 },
          { label: '操作', type: 'button', fixed: 'right', width: 110, btnList: [{ label: '调整金额', type: 'primary', size: 'mini', isShow: row => !!row.id && this.checkBtn('sys:privateSettlement:update'), handle: row => this.openActual(row) }] }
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
      if (this.activeTab === 'salesDetails') {
        return base.concat([
          { label: '销售教练', prop: 'coachName', width: 110 },
          amount('本次实收金额', 'receivedAmount'),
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
    this.coachSeq++
  },
  methods: {
    async exportReport () {
      if (this.exporting) return
      const params = this.params()
      if (!params.beginDate || !params.endDate) return this.$message.warning('请选择购买日期')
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
    repairMoney (value) {
      return value == null || value === '' ? '待核对' : '¥' + this.money(value)
    },
    async previewRepairs () {
      this.repairVisible = true
      this.repairLoading = true
      try {
        const res = await this.apis.privateSettlement_repairPreview(this.params())
        this.repairRows = res.list || []
      } catch (e) {
        this.repairRows = []
        this.$message.error((e && (e.msg || e.message)) || '补差方案加载失败')
      } finally { this.repairLoading = false }
    },
    async applyRepair (row) {
      if (this.repairBusy || row.status !== 'ready') return
      this.repairBusy = true
      try {
        await this.$confirm('本次差额 ' + this.repairMoney(row.differenceAmount) + '，执行后同步教练收入与余额，并保留原流水及补差审计。确认按当前预览方案执行？', '执行补差', { type: 'warning' })
      } catch (e) { this.repairBusy = false; return }
      try {
        await this.apis.privateSettlement_repair({ targetType: row.targetType, id: row.id, planHash: row.planHash })
        this.$message.success('补差已完成；重复请求不会重复到账')
        this.loadPage()
        await this.previewRepairs()
      } catch (e) {
        this.$message.error((e && (e.msg || e.message)) || '补差未完成，请刷新核对')
      } finally { this.repairBusy = false }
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
      return Object.assign({}, this.filters, { beginDate: (this.dateRange || [])[0] || '', endDate: (this.dateRange || [])[1] || '', page: this.pagination.offset, limit: this.pagination.limit })
    },
    reset () {
      this.initDate()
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
      this.summaryReady = false
      this.loadError = ''
      try {
        const results = await Promise.all([this.apis.privateSettlement_summary(params), this.apis['privateSettlement_' + tab](params)])
        if (seq !== this.requestSeq) return
        if (!results[0].summary || !results[1].page) throw new Error('结算数据返回异常，请重新登录后查询')
        this.summary = results[0].summary
        this.summaryReady = true
        this.rows = (results[1].page && results[1].page.list) || []
        this.pagination.total = (results[1].page && results[1].page.totalCount) || 0
      } catch (e) {
        if (seq === this.requestSeq) {
          this.rows = []; this.summary = {}; this.pagination.total = 0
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
