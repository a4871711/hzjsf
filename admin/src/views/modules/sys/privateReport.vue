<template>
  <div class="pr-wrap">
    <el-radio-group v-model="reportMode" size="small" style="margin-bottom:20px">
      <el-radio-button label="revenue">销售与消课报表</el-radio-button>
      <el-radio-button label="settlement">教练结算报表</el-radio-button>
    </el-radio-group>
    <private-settlement v-if="reportMode === 'settlement'" />
    <div v-show="reportMode === 'revenue'">
    <!-- 顶部公共筛选 -->
    <el-form :inline="true" size="small" class="pr-filter">
      <el-form-item label="统计日期" required>
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="yyyy-MM-dd"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          @change="onDateChange">
        </el-date-picker>
      </el-form-item>
      <el-form-item label="门店">
        <el-select v-model="filters.storeId" filterable clearable placeholder="全部门店" style="width:160px">
          <el-option v-for="op in storeOptions" :label="op.label" :value="op.value" :key="op.value"></el-option>
        </el-select>
      </el-form-item>
      <el-form-item label="教练">
        <el-select
          v-model="filters.coachId"
          filterable
          remote
          clearable
          reserve-keyword
          :remote-method="searchCoachOptions"
          :loading="coachLoading"
          placeholder="输入绑定手机号、姓名或ID"
          style="width:220px">
          <el-option
            v-for="op in coachOptions"
            :key="op.id"
            :label="coachOptionLabel(op)"
            :value="op.id">
          </el-option>
        </el-select>
      </el-form-item>
      <el-form-item label="课程">
        <el-input v-model="filters.productName" placeholder="课程/商品" style="width:140px"></el-input>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="el-icon-search" @click="query">查询</el-button>
      </el-form-item>
    </el-form>

    <!-- 口径说明 -->
    <div class="pr-caliber">
      销售收入按订单购买时间、购买门店统计；净收入 = 实收总额 - 退款登记。教练/课程消课与提成仍按预约完成日期统计。
    </div>

    <!-- 统计卡片 -->
    <el-row :gutter="16" class="pr-stat">
      <el-col :span="6">
        <div class="pr-card">
          <div class="pr-num">{{ summary.salesOrderCount || 0 }}</div>
          <div class="pr-label">销售订单（{{ summary.storeCount || 0 }} 家门店）</div>
        </div>
      </el-col>
      <el-col :span="6">
        <div class="pr-card">
          <div class="pr-num">¥{{ money(summary.paidAmount) }}</div>
          <div class="pr-label">实收总额</div>
        </div>
      </el-col>
      <el-col :span="6">
        <div class="pr-card">
          <div class="pr-num pr-refund">¥{{ money(summary.refundAmount) }}</div>
          <div class="pr-label">退款登记</div>
        </div>
      </el-col>
      <el-col :span="6">
        <div class="pr-card pr-card-profit">
          <div class="pr-num">¥{{ money(summary.netAmount) }}</div>
          <div class="pr-label">净收入</div>
        </div>
      </el-col>
    </el-row>

    <!-- 销售收入为主报表，消课与提成作为辅助报表 -->
    <el-tabs v-model="activeTab" @tab-click="onTab">
      <el-tab-pane label="销售概览" name="summary">
        <el-descriptions :column="2" border size="medium">
          <el-descriptions-item label="销售订单">{{ summary.salesOrderCount || 0 }} 单</el-descriptions-item>
          <el-descriptions-item label="涉及门店">{{ summary.storeCount || 0 }} 家</el-descriptions-item>
          <el-descriptions-item label="实收总额">¥{{ money(summary.paidAmount) }}</el-descriptions-item>
          <el-descriptions-item label="退款登记"><span class="pr-danger">¥{{ money(summary.refundAmount) }}</span></el-descriptions-item>
          <el-descriptions-item label="净收入"><span class="pr-green">¥{{ money(summary.netAmount) }}</span></el-descriptions-item>
        </el-descriptions>
        <div class="pr-section-title">消课与提成（按预约完成日期）</div>
        <el-descriptions :column="2" border size="medium">
          <el-descriptions-item label="核销课时">{{ summary.totalLessons || 0 }} 节</el-descriptions-item>
          <el-descriptions-item label="分摊收入">¥{{ money(summary.income) }}</el-descriptions-item>
          <el-descriptions-item label="课时成本">¥{{ money(summary.cost) }}</el-descriptions-item>
          <el-descriptions-item label="分摊毛利"><span class="pr-green">¥{{ money(summary.grossProfit) }}</span></el-descriptions-item>
          <el-descriptions-item label="分摊毛利率"><span class="pr-green">{{ rate(summary.grossRate) }}</span></el-descriptions-item>
        </el-descriptions>
      </el-tab-pane>

      <el-tab-pane label="门店收入" name="store">
        <div class="pr-caliber">各门店净收入合计应等于上方净收入。点击“查看订单”可下钻到该门店的订单明细。</div>
        <r-table :isSelection="false" :isHandle="false" :isPagination="true"
          :tableData="tableData" :tableCols="storeCols" :tablePage="pagination" :loading="tableLoading" @refresh="pageTable" />
      </el-tab-pane>

      <el-tab-pane label="教练消课" name="coach">
        <r-table :isSelection="false" :isHandle="false" :isPagination="true"
          :tableData="tableData" :tableCols="coachCols" :tablePage="pagination" :loading="tableLoading" @refresh="pageTable" />
      </el-tab-pane>

      <el-tab-pane label="课程消课" name="course">
        <r-table :isSelection="false" :isHandle="false" :isPagination="true"
          :tableData="tableData" :tableCols="courseCols" :tablePage="pagination" :loading="tableLoading" @refresh="pageTable" />
      </el-tab-pane>

      <el-tab-pane label="订单明细" name="detail">
        <r-table :isSelection="false" :isHandle="false" :isPagination="true"
          :tableData="tableData" :tableCols="detailCols" :tablePage="pagination" :loading="tableLoading" @refresh="pageTable" />
      </el-tab-pane>

      <el-tab-pane label="消课异常" name="abnormal">
        <div class="pr-caliber">异常数据：完成核销行中缺门店 / 缺教练 / 未配按课时提成(课时成本按0)，不计入正式汇总。</div>
        <r-table :isSelection="false" :isHandle="false" :isPagination="true"
          :tableData="tableData" :tableCols="abnormalCols" :tablePage="pagination" :loading="tableLoading" @refresh="pageTable" />
      </el-tab-pane>
    </el-tabs>
    </div>
  </div>
</template>

<script>
import PrivateSettlement from './privateSettlement.vue'

export default {
  components: { PrivateSettlement },
  data () {
    return {
      reportMode: 'revenue',
      activeTab: 'summary',
      storeOptions: [],
      coachOptions: [],
      coachLoading: false,
      coachSearchSeq: 0,
      dateRange: [],
      filters: {
        storeId: '',
        coachId: '',
        productName: ''
      },
      summary: {},
      tableLoading: false,
      tableData: [],
      pagination: { limit: 10, page: 1, offset: 1, total: 0 },
      storeCols: [
        { label: '购买门店', prop: 'groupName' },
        { label: '订单数', prop: 'orderCount', width: 100 },
        { label: '实收总额', prop: 'paidAmount', formatter: e => '¥' + this.money(e.paidAmount) },
        { label: '退款登记', prop: 'refundAmount', itemClass: () => 'pr-danger', formatter: e => '¥' + this.money(e.refundAmount) },
        { label: '净收入', prop: 'netAmount', itemClass: () => 'pr-green', formatter: e => '¥' + this.money(e.netAmount) },
        {
          label: '操作',
          type: 'button',
          width: 120,
          btnList: [
            { label: '查看订单', type: 'primary', size: 'mini', handle: row => this.viewStoreDetail(row) }
          ]
        }
      ],
      coachCols: [
        { label: '教练姓名', prop: 'groupName' },
        { label: '所属门店', prop: 'coachStoreName' },
        { label: '完成课时', prop: 'finishLessons' },
        { label: '收入', prop: 'income', formatter: e => '¥' + this.money(e.income) },
        { label: '成本', prop: 'cost', formatter: e => '¥' + this.money(e.cost) },
        { label: '毛利', prop: 'grossProfit', itemClass: () => 'pr-green', formatter: e => '¥' + this.money(e.grossProfit) },
        { label: '毛利率', prop: 'grossRate', itemClass: () => 'pr-green', formatter: e => this.rate(e.grossRate) }
      ],
      courseCols: [
        { label: '课程名', prop: 'groupName' },
        { label: '完成课时', prop: 'finishLessons' },
        { label: '收入', prop: 'income', formatter: e => '¥' + this.money(e.income) },
        { label: '成本', prop: 'cost', formatter: e => '¥' + this.money(e.cost) },
        { label: '毛利', prop: 'grossProfit', itemClass: () => 'pr-green', formatter: e => '¥' + this.money(e.grossProfit) },
        { label: '毛利率', prop: 'grossRate', itemClass: () => 'pr-green', formatter: e => this.rate(e.grossRate) }
      ],
      detailCols: [
        { label: '购买时间', prop: 'purchaseDate', width: 150 },
        { label: '购买门店', prop: 'storeName' },
        { label: '订单号', prop: 'orderNo', width: 180 },
        { label: '会员', prop: 'memberInfo' },
        { label: '会员类型', prop: 'memberType', width: 90 },
        { label: '商品', prop: 'productName' },
        { label: '教练', prop: 'coachName' },
        { label: '支付方式', prop: 'payMethod', width: 90, formatter: e => this.payMethodText(e.payMethod) },
        { label: '实收金额', prop: 'paidAmount', formatter: e => '¥' + this.money(e.paidAmount) },
        { label: '退款登记', prop: 'refundAmount', itemClass: () => 'pr-danger', formatter: e => '¥' + this.money(e.refundAmount) },
        { label: '净收入', prop: 'netAmount', itemClass: () => 'pr-green', formatter: e => '¥' + this.money(e.netAmount) },
        { label: '订单状态', prop: 'orderStatus', width: 90, formatter: e => this.orderStatusText(e.orderStatus) }
      ],
      abnormalCols: [
        { label: '完成日期', prop: 'finishDate', width: 120 },
        { label: '订单号', prop: 'orderNo', width: 180 },
        { label: '课程', prop: 'productName' },
        { label: '门店ID', prop: 'storeId', width: 90 },
        { label: '教练ID', prop: 'coachId', width: 90 },
        { label: '异常原因', prop: 'abnormalReason', itemClass: () => 'pr-danger' }
      ]
    }
  },
  mounted () {
    this.initDate()
    this.getStoreList()
    this.query()
  },
  methods: {
    money (v) {
      var n = Number(v)
      if (isNaN(n)) return '0.00'
      return n.toFixed(2)
    },
    rate (v) {
      if (v === null || v === undefined || v === '') return '0%'
      var n = Number(v)
      if (isNaN(n)) return '0%'
      return n.toFixed(2) + '%'
    },
    payMethodText (m) {
      var map = { 1: '微信', 2: '支付宝', 3: '储值', 4: '分期', 9: '其他' }
      return map[m] || '—'
    },
    orderStatusText (status) {
      var map = { 1: '首付已付', 2: '已结清', 4: '已退款' }
      return map[status] || '—'
    },
    initDate () {
      var now = new Date()
      var start = new Date(now.getTime() - 29 * 24 * 3600 * 1000)
      this.dateRange = [this.parseTime(start, '{y}-{m}-{d}'), this.parseTime(now, '{y}-{m}-{d}')]
    },
    onDateChange () {
      // 日期改变仅更新绑定，点查询才生效
    },
    baseParams () {
      var range = this.dateRange || []
      return {
        beginDate: range[0] || '',
        endDate: range[1] || '',
        storeId: this.filters.storeId,
        coachId: this.filters.coachId,
        productName: this.filters.productName
      }
    },
    coachOptionLabel (item) {
      var mobile = item.boundMobile ? ' ' + item.boundMobile : ' 未绑定手机号'
      return (item.coachName || '未命名教练') + mobile + '（ID:' + item.id + '）'
    },
    async searchCoachOptions (keyword) {
      var value = (keyword || '').trim()
      var seq = ++this.coachSearchSeq
      if (!value) {
        this.coachOptions = []
        this.coachLoading = false
        return
      }
      this.coachLoading = true
      try {
        var res = await this.apis.privateReport_coachOptions({ keyword: value })
        if (seq === this.coachSearchSeq) {
          this.coachOptions = (res && res.list) || []
        }
      } catch (e) {
        if (seq === this.coachSearchSeq) {
          this.coachOptions = []
        }
      } finally {
        if (seq === this.coachSearchSeq) {
          this.coachLoading = false
        }
      }
    },
    async getStoreList () {
      var res = await this.apis.store_list({ page: 1, limit: 999 })
      var list = (res.page && res.page.list) || []
      this.storeOptions = list.map(function (item) { return { value: item.storeAddrId, label: item.storeName } })
    },
    query () {
      var range = this.dateRange || []
      if (!range[0] || !range[1]) {
        return this.$message.warning('请选择统计日期')
      }
      this.pagination.offset = 1
      this.pagination.page = 1
      this.getSummary()
      this.loadTab()
    },
    async getSummary () {
      try {
        var res = await this.apis.privateReport_summary(this.baseParams())
        this.summary = (res && res.summary) || {}
      } catch (e) { this.summary = {} }
    },
    onTab () {
      this.pagination.offset = 1
      this.pagination.page = 1
      this.loadTab()
    },
    viewStoreDetail (row) {
      // 下钻时复用页面公共门店条件，确保明细金额与所选门店汇总口径完全一致。
      this.filters.storeId = row.storeId
      this.activeTab = 'detail'
      this.pagination.offset = 1
      this.pagination.page = 1
      this.getSummary()
      this.$nextTick(() => this.loadTab())
    },
    pageTable (p) {
      if (p) this.pagination.offset = p.page
      this.loadTab()
    },
    loadTab () {
      if (this.activeTab === 'summary') {
        this.tableData = []
        return
      }
      var range = this.dateRange || []
      if (!range[0] || !range[1]) return
      var apiMap = {
        store: 'privateReport_storeReport',
        coach: 'privateReport_coachReport',
        course: 'privateReport_courseReport',
        detail: 'privateReport_detailReport',
        abnormal: 'privateReport_abnormalList'
      }
      var fn = apiMap[this.activeTab]
      if (!fn) return
      var params = Object.assign({}, this.baseParams(), {
        page: this.pagination.offset,
        limit: this.pagination.limit
      })
      this.tableLoading = true
      this.apis[fn](params).then((res) => {
        this.tableData = (res.page && res.page.list) || []
        this.pagination.total = res.page ? res.page.totalCount : 0
      }).catch(() => {
        this.tableData = []
        this.pagination.total = 0
      }).finally(() => {
        this.tableLoading = false
      })
    }
  }
}
</script>

<style scoped lang="scss">
.pr-wrap {
  padding: 6px 0;
}
.pr-filter {
  margin-bottom: 6px;
}
.pr-caliber {
  margin-bottom: 16px;
  padding: 8px 14px;
  background: #f4f4f5;
  border-radius: 4px;
  color: #909399;
  font-size: 13px;
}
.pr-stat {
  margin-bottom: 20px;
}
.pr-section-title {
  margin: 22px 0 10px;
  padding-left: 10px;
  border-left: 3px solid #409eff;
  color: #303133;
  font-size: 15px;
  font-weight: bold;
}
.pr-card {
  padding: 18px 20px;
  border-radius: 6px;
  background: #f5f7fa;
  .pr-num {
    font-size: 26px;
    font-weight: bold;
    color: #303133;
    line-height: 1.2;
  }
  .pr-label {
    margin-top: 6px;
    font-size: 13px;
    color: #909399;
  }
}
.pr-refund {
  color: #f56c6c !important;
}
.pr-card-profit {
  background: #f0f9eb;
  .pr-num {
    color: #67c23a;
  }
  .pr-label {
    color: #67c23a;
  }
}
</style>
<style>
.pr-green { color: #67c23a; font-weight: bold; }
.pr-danger { color: #f56c6c; }
</style>
