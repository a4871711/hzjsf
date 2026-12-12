<template>
  <div class="store-other-income-page">
    <el-tabs v-model="activeTab" @tab-click="onTabChange">
      <!-- Tab 1: 记一笔其他收入 -->
      <el-tab-pane label="其他收入" name="income">
        <el-form :inline="true" size="small" class="filter-bar">
          <el-form-item label="归属门店">
            <el-select v-model="incomeQuery.storeAddrId" clearable filterable placeholder="全部门店" style="width:180px">
              <el-option v-for="item in storeOptions" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="入账时间">
            <el-date-picker
              v-model="incomeQuery.dateRange"
              type="daterange"
              value-format="yyyy-MM-dd"
              start-placeholder="开始日期"
              end-placeholder="结束日期"
              style="width:240px" />
          </el-form-item>
          <el-form-item>
            <el-input v-model.trim="incomeQuery.keyword" clearable placeholder="收款方式/类目/备注/账号" style="width:200px" @keyup.enter.native="searchIncome" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="searchIncome">查询</el-button>
            <el-button @click="resetIncome">重置</el-button>
            <el-button type="success" icon="el-icon-plus" @click="openForm(1, null)">记一笔其他收入</el-button>
          </el-form-item>
        </el-form>

        <div class="summary-strip">
          <span>其他收入合计：<strong class="income-amount">+¥{{ incomeSummary.totalAmount }}</strong></span>
          <span class="summary-count">共 {{ incomeSummary.totalCount }} 笔</span>
        </div>

        <el-table :data="incomeList" v-loading="incomeLoading" border size="medium"
          :header-cell-style="{ backgroundColor: '#f5f7fa', fontWeight: 'bold', color: '#606266' }">
          <el-table-column label="序号" width="70" align="center">
            <template slot-scope="scope">{{ (incomePage.page - 1) * incomePage.limit + scope.$index + 1 }}</template>
          </el-table-column>
          <el-table-column label="归属门店" prop="storeName" min-width="140" align="center" />
          <el-table-column label="收款金额" width="120" align="center">
            <template slot-scope="scope"><span class="income-amount">+¥{{ scope.row.amount }}</span></template>
          </el-table-column>
          <el-table-column label="收款方式" prop="payMethod" width="110" align="center" />
          <el-table-column label="收入类目" prop="itemName" width="120" align="center" />
          <el-table-column label="入账时间" prop="incomeTime" width="165" align="center" />
          <el-table-column label="备注" prop="remark" min-width="180" show-overflow-tooltip>
            <template slot-scope="scope">{{ scope.row.remark || '-' }}</template>
          </el-table-column>
          <el-table-column label="凭证" width="110" align="center">
            <template slot-scope="scope">
              <el-button v-if="scope.row.voucherUrls && scope.row.voucherUrls.length" type="text" size="mini" @click="openVoucherPreview(scope.row.voucherUrls)">
                查看({{ scope.row.voucherUrls.length }})
              </el-button>
              <span v-else>-</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="160" align="center" fixed="right">
            <template slot-scope="scope">
              <el-button type="primary" size="mini" :disabled="!scope.row.canEdit" @click="openForm(1, scope.row)">编辑</el-button>
              <el-button type="danger" size="mini" :disabled="!scope.row.canEdit" @click="deleteRow(1, scope.row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="pager-wrap">
          <el-pagination
            @current-change="onIncomePageChange"
            @size-change="onIncomeSizeChange"
            :current-page="incomePage.page"
            :page-size="incomePage.limit"
            :page-sizes="[10, 20, 50, 100]"
            layout="total, sizes, prev, pager, next, jumper"
            :total="incomePage.total" />
        </div>
      </el-tab-pane>

      <!-- Tab 2: 记一笔退费 -->
      <el-tab-pane label="退费记录" name="refund">
        <el-form :inline="true" size="small" class="filter-bar">
          <el-form-item label="归属门店">
            <el-select v-model="refundQuery.storeAddrId" clearable filterable placeholder="全部门店" style="width:180px">
              <el-option v-for="item in storeOptions" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="退费时间">
            <el-date-picker
              v-model="refundQuery.dateRange"
              type="daterange"
              value-format="yyyy-MM-dd"
              start-placeholder="开始日期"
              end-placeholder="结束日期"
              style="width:240px" />
          </el-form-item>
          <el-form-item>
            <el-input v-model.trim="refundQuery.keyword" clearable placeholder="退费方式/备注/账号" style="width:200px" @keyup.enter.native="searchRefund" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="searchRefund">查询</el-button>
            <el-button @click="resetRefund">重置</el-button>
            <el-button type="danger" icon="el-icon-plus" @click="openForm(2, null)">记一笔退费</el-button>
          </el-form-item>
        </el-form>

        <div class="summary-strip">
          <span>退费合计：<strong class="refund-amount">-¥{{ refundSummary.totalAmount }}</strong></span>
          <span class="summary-count">共 {{ refundSummary.totalCount }} 笔</span>
        </div>

        <el-table :data="refundList" v-loading="refundLoading" border size="medium"
          :header-cell-style="{ backgroundColor: '#f5f7fa', fontWeight: 'bold', color: '#606266' }">
          <el-table-column label="序号" width="70" align="center">
            <template slot-scope="scope">{{ (refundPage.page - 1) * refundPage.limit + scope.$index + 1 }}</template>
          </el-table-column>
          <el-table-column label="退费金额" width="120" align="center">
            <template slot-scope="scope"><span class="refund-amount">-¥{{ scope.row.amount }}</span></template>
          </el-table-column>
          <el-table-column label="退费方式" prop="payMethod" width="120" align="center" />
          <el-table-column label="归属门店" prop="storeName" min-width="140" align="center" />
          <el-table-column label="退费时间" prop="incomeTime" width="165" align="center" />
          <el-table-column label="备注" prop="remark" min-width="180" show-overflow-tooltip>
            <template slot-scope="scope">{{ scope.row.remark || '-' }}</template>
          </el-table-column>
          <el-table-column label="凭证" width="110" align="center">
            <template slot-scope="scope">
              <el-button v-if="scope.row.voucherUrls && scope.row.voucherUrls.length" type="text" size="mini" @click="openVoucherPreview(scope.row.voucherUrls)">
                查看({{ scope.row.voucherUrls.length }})
              </el-button>
              <span v-else>-</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="160" align="center" fixed="right">
            <template slot-scope="scope">
              <el-button type="primary" size="mini" :disabled="!scope.row.canEdit" @click="openForm(2, scope.row)">编辑</el-button>
              <el-button type="danger" size="mini" :disabled="!scope.row.canEdit" @click="deleteRow(2, scope.row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="pager-wrap">
          <el-pagination
            @current-change="onRefundPageChange"
            @size-change="onRefundSizeChange"
            :current-page="refundPage.page"
            :page-size="refundPage.limit"
            :page-sizes="[10, 20, 50, 100]"
            layout="total, sizes, prev, pager, next, jumper"
            :total="refundPage.total" />
        </div>
      </el-tab-pane>

      <!-- Tab 3: 操作记录（含收入和退费的修改与删除记录） -->
      <el-tab-pane label="操作记录" name="logs">
        <el-form :inline="true" size="small" class="filter-bar">
          <el-form-item label="业务类型">
            <el-select v-model="logQuery.recordType" clearable placeholder="全部" style="width:130px">
              <el-option :value="1" label="其他收入" />
              <el-option :value="2" label="退费" />
            </el-select>
          </el-form-item>
          <el-form-item label="操作类型">
            <el-select v-model="logQuery.actionType" clearable placeholder="全部" style="width:120px">
              <el-option value="UPDATE" label="修改" />
              <el-option value="DELETE" label="删除" />
            </el-select>
          </el-form-item>
          <el-form-item label="归属门店">
            <el-select v-model="logQuery.storeAddrId" clearable filterable placeholder="全部门店" style="width:170px">
              <el-option v-for="item in storeOptions" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="操作时间">
            <el-date-picker
              v-model="logQuery.dateRange"
              type="daterange"
              value-format="yyyy-MM-dd"
              start-placeholder="开始日期"
              end-placeholder="结束日期"
              style="width:240px" />
          </el-form-item>
          <el-form-item>
            <el-input v-model.trim="logQuery.keyword" clearable placeholder="操作账号/操作记录内容" style="width:200px" @keyup.enter.native="searchLogs" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="searchLogs">查询</el-button>
            <el-button @click="resetLogs">重置</el-button>
          </el-form-item>
        </el-form>

        <el-table :data="logList" v-loading="logLoading" border size="medium"
          :header-cell-style="{ backgroundColor: '#f5f7fa', fontWeight: 'bold', color: '#606266' }">
          <el-table-column label="序号" width="70" align="center">
            <template slot-scope="scope">{{ (logPage.page - 1) * logPage.limit + scope.$index + 1 }}</template>
          </el-table-column>
          <el-table-column label="操作账号" prop="operatorName" width="140" align="center" />
          <el-table-column label="业务类型" width="100" align="center">
            <template slot-scope="scope">
              <el-tag :type="Number(scope.row.recordType) === 2 ? 'danger' : 'success'" size="mini">
                {{ Number(scope.row.recordType) === 2 ? '退费' : '其他收入' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作类型" width="90" align="center">
            <template slot-scope="scope">
              <el-tag :type="scope.row.actionType === 'DELETE' ? 'danger' : 'warning'" size="mini">
                {{ scope.row.actionType === 'DELETE' ? '删除' : '修改' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="归属门店" prop="storeName" width="150" align="center">
            <template slot-scope="scope">{{ scope.row.storeName || '-' }}</template>
          </el-table-column>
          <el-table-column label="操作记录" prop="changeSummary" min-width="320" />
          <el-table-column label="操作时间" prop="createdAt" width="165" align="center" />
        </el-table>

        <div class="pager-wrap">
          <el-pagination
            @current-change="onLogPageChange"
            @size-change="onLogSizeChange"
            :current-page="logPage.page"
            :page-size="logPage.limit"
            :page-sizes="[10, 20, 50, 100]"
            layout="total, sizes, prev, pager, next, jumper"
            :total="logPage.total" />
        </div>
      </el-tab-pane>
    </el-tabs>

    <!-- 新增 / 编辑弹窗 -->
    <el-dialog :title="formDialogTitle" :visible.sync="formVisible" width="580px" :close-on-click-modal="false">
      <el-form :model="form" label-width="100px" size="small">
        <el-form-item label="归属门店" required>
          <el-select v-model="form.storeAddrId" filterable placeholder="请选择归属门店" style="width:100%">
            <el-option v-for="item in storeOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item :label="form.recordType === 2 ? '退费金额' : '收款金额'" required>
          <el-input v-model.trim="form.amount" placeholder="请输入正数金额，最多两位小数">
            <template slot="prepend">¥</template>
          </el-input>
        </el-form-item>
        <el-form-item :label="form.recordType === 2 ? '退费方式' : '收款方式'" required>
          <el-select v-if="form.recordType === 1" v-model="form.payMethod" placeholder="请选择收款方式" style="width:100%">
            <el-option v-for="opt in incomePayMethods" :key="opt" :label="opt" :value="opt" />
          </el-select>
          <el-select v-else v-model="form.payMethod" filterable allow-create default-first-option placeholder="请选择或输入退费方式" style="width:100%">
            <el-option v-for="opt in refundPayMethods" :key="opt" :label="opt" :value="opt" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.recordType === 1" label="收入类目" required>
          <el-select v-model="form.itemName" placeholder="请选择收入类目" style="width:100%">
            <el-option v-for="opt in incomeCategories" :key="opt" :label="opt" :value="opt" />
          </el-select>
        </el-form-item>
        <el-form-item :label="form.recordType === 2 ? '退费时间' : '入账时间'" required>
          <el-date-picker
            v-model="form.incomeTime"
            type="datetime"
            value-format="yyyy-MM-dd HH:mm:ss"
            placeholder="请选择时间"
            style="width:100%" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input type="textarea" :rows="3" v-model.trim="form.remark" maxlength="500" show-word-limit placeholder="选填，可说明具体收款或退费情况" />
        </el-form-item>
        <el-form-item label="凭证">
          <div class="voucher-editor">
            <div class="voucher-thumb" v-for="(item, idx) in formVouchers" :key="item.key">
              <img v-if="item.url" :src="item.url" class="voucher-img" @click="openSingleImage(item.url)" />
              <div v-else class="voucher-loading">加载中</div>
              <i class="el-icon-close voucher-del" @click="removeVoucher(idx)" />
            </div>
            <label v-if="formVouchers.length < 3" class="voucher-upload-btn">
              <i class="el-icon-plus" />
              <span>{{ voucherUploading ? '上传中...' : '上传凭证' }}</span>
              <input type="file" accept="image/jpeg,image/png,image/webp" style="display:none" :disabled="voucherUploading" @change="onVoucherFileChange" />
            </label>
          </div>
          <div class="voucher-tip">支持 JPG/PNG/WebP 图片，最多上传 3 张</div>
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="formVisible = false" :disabled="formSaving">取消</el-button>
        <el-button type="primary" :loading="formSaving" @click="submitForm">确定保存</el-button>
      </span>
    </el-dialog>

    <!-- 凭证预览弹窗 -->
    <el-dialog title="凭证预览" :visible.sync="previewVisible" width="700px" append-to-body>
      <div v-loading="previewLoading" class="preview-gallery">
        <div v-if="!previewImages.length && !previewLoading" class="preview-empty">暂无可预览凭证</div>
        <img v-for="(url, i) in previewImages" :key="i" :src="url" class="preview-img" />
      </div>
      <span slot="footer">
        <el-button @click="previewVisible = false">关闭</el-button>
      </span>
    </el-dialog>
  </div>
</template>

<script>
export default {
  data () {
    return {
      activeTab: 'income',
      storeOptions: [],
      incomePayMethods: ['现金', '支付宝', 'POS', '二维码', '其他'],
      incomeCategories: ['月卡', '双月卡', '权益卡', '季卡', '多月卡', '私教', '其他'],
      refundPayMethods: ['线下', '现金', '支付宝', '微信', 'POS', '原路退回', '其他'],
      // 其他收入列表
      incomeLoading: false,
      incomeList: [],
      incomeSummary: { totalAmount: '0.00', totalCount: 0 },
      incomeQuery: { storeAddrId: '', dateRange: [], keyword: '' },
      incomePage: { page: 1, limit: 10, total: 0 },
      // 退费列表
      refundLoading: false,
      refundList: [],
      refundSummary: { totalAmount: '0.00', totalCount: 0 },
      refundQuery: { storeAddrId: '', dateRange: [], keyword: '' },
      refundPage: { page: 1, limit: 10, total: 0 },
      // 操作记录
      logLoading: false,
      logList: [],
      logQuery: { recordType: '', actionType: '', storeAddrId: '', dateRange: [], keyword: '' },
      logPage: { page: 1, limit: 10, total: 0 },
      // 新增/编辑表单
      formVisible: false,
      formSaving: false,
      voucherUploading: false,
      form: this.blankForm(1),
      formVouchers: [],
      // 凭证预览
      previewVisible: false,
      previewLoading: false,
      previewImages: [],
      voucherBlobCache: {}
    }
  },
  computed: {
    formDialogTitle () {
      if (this.form.recordType === 2) {
        return this.form.id ? '编辑退费记录' : '记一笔退费'
      }
      return this.form.id ? '编辑其他收入' : '记一笔其他收入'
    }
  },
  mounted () {
    this.initDefaultDates()
    this.getStoreList()
    this.loadIncomeList()
  },
  beforeDestroy () {
    Object.keys(this.voucherBlobCache).forEach((k) => {
      try { window.URL.revokeObjectURL(this.voucherBlobCache[k]) } catch (e) {}
    })
  },
  methods: {
    initDefaultDates () {
      var today = new Date()
      var start = new Date(today.getTime() - 29 * 24 * 3600 * 1000)
      var range = [this.parseTime(start, '{y}-{m}-{d}'), this.parseTime(today, '{y}-{m}-{d}')]
      this.incomeQuery.dateRange = range.slice()
      this.refundQuery.dateRange = range.slice()
      this.logQuery.dateRange = range.slice()
    },
    blankForm (recordType) {
      return {
        id: null,
        recordType: recordType || 1,
        storeAddrId: '',
        amount: '',
        payMethod: recordType === 2 ? '线下' : '',
        itemName: recordType === 2 ? '退费' : '',
        incomeTime: this.parseTime(new Date(), '{y}-{m}-{d} {h}:{i}:{s}'),
        remark: ''
      }
    },
    async getStoreList () {
      try {
        var res = await this.apis.store_list({ page: 1, limit: 999 })
        var list = (res.page && res.page.list) || []
        this.storeOptions = list.map(function (item) {
          return { value: item.storeAddrId, label: item.storeName }
        })
      } catch (e) {
        this.storeOptions = []
      }
    },
    onTabChange () {
      if (this.activeTab === 'income') {
        this.loadIncomeList()
      } else if (this.activeTab === 'refund') {
        this.loadRefundList()
      } else {
        this.loadAuditLogs()
      }
    },
    // ===== 其他收入 =====
    searchIncome () {
      this.incomePage.page = 1
      this.loadIncomeList()
    },
    resetIncome () {
      this.incomeQuery = { storeAddrId: '', dateRange: [], keyword: '' }
      this.initDefaultDates()
      this.incomePage.page = 1
      this.loadIncomeList()
    },
    onIncomePageChange (val) {
      this.incomePage.page = val
      this.loadIncomeList()
    },
    onIncomeSizeChange (val) {
      this.incomePage.limit = val
      this.incomePage.page = 1
      this.loadIncomeList()
    },
    async loadIncomeList () {
      this.incomeLoading = true
      try {
        var range = this.incomeQuery.dateRange || []
        var res = await this.apis.otherIncome_list({
          recordType: 1,
          storeAddrId: this.incomeQuery.storeAddrId || undefined,
          sdate: range[0] || undefined,
          edate: range[1] || undefined,
          allTime: range.length === 2 ? 0 : 1,
          keyword: this.incomeQuery.keyword || undefined,
          page: this.incomePage.page,
          limit: this.incomePage.limit
        })
        var data = (res && res.data) || {}
        this.incomeList = data.list || []
        this.incomePage.total = Number(data.totalCount) || 0
        this.incomeSummary = {
          totalAmount: data.totalAmount || '0.00',
          totalCount: Number(data.totalCount) || 0
        }
      } finally {
        this.incomeLoading = false
      }
    },
    // ===== 退费记录 =====
    searchRefund () {
      this.refundPage.page = 1
      this.loadRefundList()
    },
    resetRefund () {
      this.refundQuery = { storeAddrId: '', dateRange: [], keyword: '' }
      this.initDefaultDates()
      this.refundPage.page = 1
      this.loadRefundList()
    },
    onRefundPageChange (val) {
      this.refundPage.page = val
      this.loadRefundList()
    },
    onRefundSizeChange (val) {
      this.refundPage.limit = val
      this.refundPage.page = 1
      this.loadRefundList()
    },
    async loadRefundList () {
      this.refundLoading = true
      try {
        var range = this.refundQuery.dateRange || []
        var res = await this.apis.otherIncome_list({
          recordType: 2,
          storeAddrId: this.refundQuery.storeAddrId || undefined,
          sdate: range[0] || undefined,
          edate: range[1] || undefined,
          allTime: range.length === 2 ? 0 : 1,
          keyword: this.refundQuery.keyword || undefined,
          page: this.refundPage.page,
          limit: this.refundPage.limit
        })
        var data = (res && res.data) || {}
        this.refundList = data.list || []
        this.refundPage.total = Number(data.totalCount) || 0
        this.refundSummary = {
          totalAmount: data.totalAmount || '0.00',
          totalCount: Number(data.totalCount) || 0
        }
      } finally {
        this.refundLoading = false
      }
    },
    // ===== 操作记录 =====
    searchLogs () {
      this.logPage.page = 1
      this.loadAuditLogs()
    },
    resetLogs () {
      this.logQuery = { recordType: '', actionType: '', storeAddrId: '', dateRange: [], keyword: '' }
      this.initDefaultDates()
      this.logPage.page = 1
      this.loadAuditLogs()
    },
    onLogPageChange (val) {
      this.logPage.page = val
      this.loadAuditLogs()
    },
    onLogSizeChange (val) {
      this.logPage.limit = val
      this.logPage.page = 1
      this.loadAuditLogs()
    },
    async loadAuditLogs () {
      this.logLoading = true
      try {
        var range = this.logQuery.dateRange || []
        var res = await this.apis.otherIncome_auditLogs({
          recordType: this.logQuery.recordType !== '' ? this.logQuery.recordType : undefined,
          actionType: this.logQuery.actionType || undefined,
          storeAddrId: this.logQuery.storeAddrId || undefined,
          sdate: range[0] || undefined,
          edate: range[1] || undefined,
          keyword: this.logQuery.keyword || undefined,
          page: this.logPage.page,
          limit: this.logPage.limit
        })
        var data = (res && res.data) || {}
        this.logList = data.list || []
        this.logPage.total = Number(data.totalCount) || 0
      } finally {
        this.logLoading = false
      }
    },
    // ===== 新增 / 编辑 / 删除 =====
    openForm (recordType, row) {
      if (row) {
        this.form = {
          id: row.id,
          recordType: Number(row.recordType) || recordType,
          storeAddrId: row.storeAddrId,
          amount: row.amount,
          payMethod: row.payMethod,
          itemName: row.itemName || (recordType === 2 ? '退费' : ''),
          incomeTime: row.incomeTime,
          remark: row.remark || ''
        }
        var keys = Array.isArray(row.voucherUrls) ? row.voucherUrls : []
        this.formVouchers = keys.map(function (k) { return { key: k, url: '' } })
        this.formVouchers.forEach((item) => {
          this.loadVoucherUrl(item.key).then((url) => { item.url = url })
        })
      } else {
        this.form = this.blankForm(recordType)
        if (this.storeOptions.length === 1) {
          this.form.storeAddrId = this.storeOptions[0].value
        }
        this.formVouchers = []
      }
      this.formVisible = true
    },
    async onVoucherFileChange (event) {
      var file = event.target && event.target.files && event.target.files[0]
      if (!file) return
      event.target.value = ''
      if (this.formVouchers.length >= 3) {
        this.$message.warning('最多上传 3 张凭证图片')
        return
      }
      var formData = new FormData()
      formData.append('file', file)
      this.voucherUploading = true
      try {
        var res = await this.apis.otherIncome_uploadVoucher(formData)
        var key = res && res.data && res.data.voucherKey
        if (key) {
          var item = { key: key, url: '' }
          this.formVouchers.push(item)
          item.url = await this.loadVoucherUrl(key)
        } else {
          this.$message.error('凭证上传失败')
        }
      } catch (e) { /* 拦截器已提示 */ } finally {
        this.voucherUploading = false
      }
    },
    removeVoucher (index) {
      this.formVouchers.splice(index, 1)
    },
    async loadVoucherUrl (key) {
      if (!key) return ''
      if (this.voucherBlobCache[key]) return this.voucherBlobCache[key]
      try {
        var response = await this.apis.otherIncome_voucherBlob(key)
        var url = window.URL.createObjectURL(response.data)
        this.voucherBlobCache[key] = url
        return url
      } catch (e) {
        return ''
      }
    },
    async openVoucherPreview (keys) {
      this.previewImages = []
      this.previewVisible = true
      this.previewLoading = true
      try {
        var urls = await Promise.all((keys || []).map(k => this.loadVoucherUrl(k)))
        this.previewImages = urls.filter(Boolean)
      } finally {
        this.previewLoading = false
      }
    },
    openSingleImage (url) {
      if (!url) return
      this.previewImages = [url]
      this.previewVisible = true
    },
    async submitForm () {
      var f = this.form
      if (!f.storeAddrId) return this.$message.warning('请选择归属门店')
      if (!/^\d+(\.\d{1,2})?$/.test(String(f.amount)) || Number(f.amount) <= 0) {
        return this.$message.warning('请输入大于 0 的金额，最多两位小数')
      }
      if (!f.payMethod) return this.$message.warning(f.recordType === 2 ? '请选择或输入退费方式' : '请选择收款方式')
      if (f.recordType === 1 && !f.itemName) return this.$message.warning('请选择收入类目')
      if (!f.incomeTime) return this.$message.warning(f.recordType === 2 ? '请选择退费时间' : '请选择入账时间')

      var payload = {
        id: f.id || undefined,
        recordType: f.recordType,
        storeAddrId: f.storeAddrId,
        amount: f.amount,
        payMethod: f.payMethod,
        itemName: f.recordType === 2 ? (f.itemName || '退费') : f.itemName,
        incomeTime: f.incomeTime,
        remark: f.remark || '',
        voucherUrls: this.formVouchers.map(function (v) { return v.key })
      }
      this.formSaving = true
      try {
        var res = f.id ? await this.apis.otherIncome_update(payload) : await this.apis.otherIncome_save(payload)
        if (res && res.code === 0) {
          this.$message.success(f.id ? '修改成功' : '保存成功')
          this.formVisible = false
          if (f.recordType === 2) {
            this.loadRefundList()
          } else {
            this.loadIncomeList()
          }
        }
      } catch (e) { /* 拦截器已提示 */ } finally {
        this.formSaving = false
      }
    },
    deleteRow (recordType, row) {
      var label = recordType === 2 ? '退费记录' : '其他收入记录'
      this.$confirm('确定删除这条' + label + '（¥' + row.amount + '）吗？删除操作会记入操作记录。', '删除确认', {
        confirmButtonText: '确定删除',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(() => {
        return this.apis.otherIncome_delete({ id: row.id })
      }).then((res) => {
        if (res && res.code === 0) {
          this.$message.success('已删除')
          if (recordType === 2) {
            this.loadRefundList()
          } else {
            this.loadIncomeList()
          }
        }
      }).catch(() => {})
    }
  }
}
</script>

<style scoped lang="scss">
.filter-bar {
  margin-bottom: 10px;
}
.summary-strip {
  display: flex;
  align-items: center;
  gap: 20px;
  padding: 10px 16px;
  margin-bottom: 14px;
  background: #f5f7fa;
  border-radius: 4px;
  font-size: 14px;
  color: #606266;
}
.summary-count {
  color: #909399;
  font-size: 13px;
}
.income-amount {
  color: #67c23a;
  font-weight: 600;
}
.refund-amount {
  color: #f56c6c;
  font-weight: 600;
}
.pager-wrap {
  margin-top: 16px;
  text-align: right;
}
.voucher-editor {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.voucher-thumb {
  position: relative;
  width: 88px;
  height: 88px;
  border: 1px solid #dcdfe6;
  border-radius: 4px;
  overflow: hidden;
  background: #fafafa;
}
.voucher-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  cursor: pointer;
}
.voucher-loading {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: #909399;
}
.voucher-del {
  position: absolute;
  top: 2px;
  right: 2px;
  width: 18px;
  height: 18px;
  line-height: 18px;
  text-align: center;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  border-radius: 50%;
  font-size: 12px;
  cursor: pointer;
}
.voucher-upload-btn {
  width: 88px;
  height: 88px;
  border: 1px dashed #c0c4cc;
  border-radius: 4px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: #909399;
  font-size: 12px;
  cursor: pointer;
  &:hover {
    border-color: #409eff;
    color: #409eff;
  }
  i {
    font-size: 20px;
    margin-bottom: 4px;
  }
}
.voucher-tip {
  font-size: 12px;
  color: #909399;
  margin-top: 6px;
}
.preview-gallery {
  min-height: 180px;
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  justify-content: center;
}
.preview-img {
  max-width: 100%;
  max-height: 520px;
  border: 1px solid #ebeef5;
  border-radius: 4px;
}
.preview-empty {
  color: #909399;
  padding: 40px 0;
}
</style>
