<template>
  <div>
    <el-alert type="info" :closable="false" show-icon title="销售提成继续使用本页规则（按订单结算金额计算）。按商品类型配置后，现有及以后新增的同类型商品自动适用。按订单购买时的商品类型、教练和门店匹配；课时提成只能选择节次套餐并叠加教练等级比例，包月课时提成只能选择包月服务，特殊节次套餐课时提成只能选择体验服务或特殊节次套餐（二选一或都选）。" style="margin-bottom:16px" />
    <r-search ref="search" :searchData="searchData" :searchForm="searchForm" :searchHandle="searchHandle" />
    <r-table
      :isSelection="false"
      :isHandle="true"
      :isPagination="true"
      :tableData="tableData"
      :tableCols="tableCols"
      :tablePage="pagination"
      :loading="tableLoading"
      :tableHandles="tableHandles"
      rowKey="_displayKey"
      :spanMethod="spanMethod"
      @refresh="page()" />
    <r-form labelWidth="130px" :isHandle="true" :formRules="formRules" :formCols="formCols" :formHandle="formHandle" :formData="formData" ref="elForm" :inline="false" dialogWidth="780px">
      <template slot="specialCycles">
        <div class="special-cycles-box">
          <el-table :data="formData.specialCycles" border size="mini" style="width:100%">
            <el-table-column label="结算周期" width="105">
              <template slot-scope="scope">第{{ scope.$index + 1 }}结算周期</template>
            </el-table-column>
            <el-table-column label="周期天数(X天)" min-width="105">
              <template slot-scope="scope">
                <el-input v-model.trim="scope.row.days" size="mini" placeholder="如 30" />
              </template>
            </el-table-column>
            <el-table-column label="阶梯前几节(Y节)" min-width="115">
              <template slot-scope="scope">
                <el-input v-model.trim="scope.row.thresholdLessons" size="mini" placeholder="如 16" />
              </template>
            </el-table-column>
            <el-table-column label="前Y节单价(元/节)" min-width="125">
              <template slot-scope="scope">
                <el-input v-model.trim="scope.row.inThresholdFee" size="mini" placeholder="如 25" />
              </template>
            </el-table-column>
            <el-table-column label="超出后单价(元/节)" min-width="125">
              <template slot-scope="scope">
                <el-input v-model.trim="scope.row.overThresholdFee" size="mini" placeholder="如 13.5" />
              </template>
            </el-table-column>
            <el-table-column label="操作" width="60">
              <template slot-scope="scope">
                <el-button type="text" style="color:#f56c6c" :disabled="formData.specialCycles.length <= 1" @click="removeSpecialCycle(scope.$index)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div style="margin-top:8px;display:flex;justify-content:space-between;align-items:center;gap:12px">
            <el-button size="mini" type="primary" plain icon="el-icon-plus" @click="addSpecialCycle">增加结算周期</el-button>
            <span style="color:#e6a23c;font-size:12px">提示：如果有效期发生改变，更新的有效期全部并入为最后一个结算周期。</span>
          </div>
        </div>
      </template>
    </r-form>
  </div>
</template>

<script>
export default {
  components: {},
  data () {
    return {
      tableLoading: false,
      coachMap: {},
      storeMap: {},
      productTypeMap: {},
      allProductTypeOptions: [],
      hasLegacyMonthlyLessonOrders: false,
      searchData: {
        coachName: '',
        ruleType: '',
        storeId: '',
        status: ''
      },
      searchForm: [
        { type: 'input', placeholder: '教练姓名', prop: 'coachName', width: 160 },
        { type: 'select',
          placeholder: '提成方式',
          prop: 'ruleType',
          width: 150,
          options: [
          { value: 1, label: '课时提成' },
          { value: 2, label: '销售提成' },
          { value: 3, label: '包月课时提成' },
          { value: 4, label: '特殊节次套餐课时提成' }
          ] },
        { type: 'select', placeholder: '适用门店', prop: 'storeId', width: 180, options: [] },
        { type: 'select',
          placeholder: '状态',
          prop: 'status',
          width: 140,
          options: [
          { value: 1, label: '启用' },
          { value: 0, label: '停用' }
          ] }
      ],
      searchHandle: [
        { label: '搜索', type: 'primary', handle: e => this.getData() },
        { label: '重置', handle: e => this.reset() }
      ],
      tableHandles: [
        { label: '新增分成规则', type: 'primary', icon: 'el-icon-plus', isShow: () => this.checkBtn('sys:commission:save'), handle: e => this.openAdd() }
      ],
      tableData: [],
      tableCols: [
        { label: 'ID', prop: 'id', width: 70 },
        { label: '规则名称', prop: 'ruleName' },
        { label: '教练', prop: 'coachNameCsv', width: 160, formatter: e => this.coachText(e) },
        { label: '适用门店', prop: 'storeNameCsv', width: 180, formatter: e => this.storeText(e) },
        {
          label: '商品类型',
          prop: 'productTypeName',
          width: 180,
          formatter: e => e.productTypeName
        },
        { label: '提成类型', type: 'tag', width: 175, prop: 'ruleType', theme: (row) => row.ruleType === 2 ? 'warning' : (row.ruleType === 4 ? 'success' : ''), formatter: e => this.ruleTypeText(e) },
        { label: '提成规则', prop: 'commissionRate', width: 320, formatter: e => this.commissionText(e) },
        { label: '生效时间', prop: 'effectiveTime', width: 160, formatter: e => e.effectiveTime ? this.parseTime(e.effectiveTime) : '立即生效' },
        {
          label: '状态',
          type: 'switch',
          width: 100,
          prop: 'status',
          values: [1, 0],
          isDisabled: () => !this.checkBtn('sys:commission:changeStatus'),
          change: (row) => this.changeStatus(row)
        },
        {
          label: '操作',
          type: 'button',
          width: 150,
          fixed: 'right',
          btnList: [
            { label: '编辑', type: 'success', size: 'mini', icon: 'el-icon-edit', isShow: () => this.checkBtn('sys:commission:update'), handle: (row) => this.elFormDetail(row) },
            { label: '删除', type: 'danger', size: 'mini', icon: 'el-icon-delete', isShow: () => this.checkBtn('sys:commission:delete'), handle: (row) => this.del(row) }
          ]
        }
      ],
      pagination: { limit: 10, offset: 1, total: 0 },
      formData: this.blankForm(),
      formCols: [
        { type: 'input', label: '规则名称', width: 320, prop: 'ruleName' },
        { type: 'select', label: '教练', width: 320, prop: 'coachIds', multiple: true, options: [], placeholder: '请选择一个或多个教练' },
        { type: 'select', label: '适用门店', width: 320, prop: 'storeIds', multiple: true, options: [], placeholder: '留空=全部门店' },
        { type: 'select', label: '商品类型', width: 320, prop: 'productTypeIds', multiple: true, options: [], placeholder: '请选择商品类型' },
        { type: 'radio',
          label: '提成类型',
          prop: 'ruleType',
          radios: [
          { value: 1, label: '课时提成' },
          { value: 2, label: '销售提成' },
          { value: 3, label: '包月课时提成' },
          { value: 4, label: '特殊节次套餐课时提成' }
          ],
          change: value => this.onRuleTypeChange(value) },
        { type: 'input', label: '达标课时（节）', width: 320, prop: 'standardLessonCount', placeholder: '订单内全部教练有效课时合计', isShow: () => this.formData.ruleType === 3 },
        { type: 'input', label: '提成比例（%）', width: 320, prop: 'commissionRate', placeholder: '请输入 0-100 之间的数字', isShow: () => this.formData.ruleType !== 4 },
        { type: 'input', label: '未达标单节提成', width: 320, prop: 'belowStandardLessonFee', placeholder: '未达到标准时，每节固定金额', isShow: () => this.formData.ruleType === 3 },
        { type: 'slot', label: '阶梯周期配置', name: 'specialCycles', prop: 'specialCycles', isShow: () => this.formData.ruleType === 4 },
        { type: 'dateTime', label: '生效时间', width: 320, prop: 'effectiveTime', placeholder: '留空=立即生效' },
        { type: 'radio',
          label: '规则状态',
          prop: 'status',
          radios: [
          { value: 1, label: '启用' },
          { value: 0, label: '停用' }
          ] }
      ],
      formRules: {
        ruleName: [
          { required: true, message: '请输入规则名称', trigger: 'blur' }
        ],
        coachIds: [
          { type: 'array', required: true, min: 1, message: '请至少选择一名教练', trigger: 'change' }
        ],
        ruleType: [
          { required: true, message: '请选择提成方式', trigger: 'change' }
        ]
      },
      formHandle: [
        { label: '确认', type: 'primary', icon: 'el-icon-circle-plus-outline', handle: e => this.elFormSubmit() },
        { label: '取消', icon: 'el-icon-circle-close', handle: e => this.elFormVisible() }
      ]
    }
  },
  mounted () {
    this.getData()
    this.getStoreList()
    this.getRuleOptions()
  },
  methods: {
    blankForm () {
      return {
        id: '',
        ids: [],
        ruleName: '',
        coachIds: [],
        storeIds: [],
        productTypeIds: [2],
        ruleType: 1,
        lessonFee: '',
        commissionRate: '',
        standardLessonCount: '',
        belowStandardLessonFee: '',
        specialCycleConfig: '',
        specialCycles: [
          { days: 30, thresholdLessons: 16, inThresholdFee: '', overThresholdFee: '' }
        ],
        effectiveTime: '',
        status: 1
      }
    },
    csvIds (csv, fallback) {
      var value = (csv !== undefined && csv !== null && csv !== '') ? csv : fallback
      if (value === undefined || value === null || value === '') return []
      var values = Array.isArray(value) ? value : String(value).split(',')
      var result = []
      values.forEach(function (item) {
        var id = Number(item)
        if (!isNaN(id) && result.indexOf(id) === -1) result.push(id)
      })
      return result
    },
    groupIds (row) {
      return this.csvIds(row.idCsv, row.id).filter(function (id) { return id > 0 })
    },
    coachText (row) {
      return row.coachNameCsv || row.coachName || this.coachMap[row.coachId] || ('#' + row.coachId)
    },
    storeText (row) {
      if (row.storeNameCsv) return row.storeNameCsv
      return row.storeId ? (row.storeName || this.storeMap[row.storeId] || ('#' + row.storeId)) : '全部门店'
    },
    productTypeNames (row) {
      var text = row.productTypeNameCsv || (row.productTypeId
        ? (row.productTypeName || this.productTypeMap[row.productTypeId] || ('#' + row.productTypeId))
        : '全部可适用类型（默认规则）')
      return String(text).split('、').map(function (name) {
        return name.trim()
      }).filter(function (name) {
        return name !== ''
      })
    },
    expandProductTypeRows (rows) {
      var displayRows = []
      rows.forEach((row, groupIndex) => {
        var productTypeNames = this.productTypeNames(row)
        productTypeNames.forEach(function (productTypeName, typeIndex) {
          displayRows.push(Object.assign({}, row, {
            productTypeName: productTypeName,
            _displayKey: String(row.id) + '-' + groupIndex + '-' + typeIndex,
            _groupStart: typeIndex === 0,
            _groupSize: productTypeNames.length
          }))
        })
      })
      return displayRows
    },
    spanMethod ({ row, columnIndex }) {
      // 商品类型列每个类型一行，其他列按同一规则纵向合并。
      if (columnIndex === 4) return [1, 1]
      return row._groupStart ? [row._groupSize, 1] : [0, 0]
    },
    commissionText (row) {
      if (row.ruleType === 4) {
        var cycles = this.parseSpecialCycles(row.specialCycleConfig)
        if (!cycles.length) return '待配置阶梯周期'
        return cycles.map(function (c, idx) {
          return '第' + (idx + 1) + '周期(' + c.days + '天)：前' + c.thresholdLessons + '节¥' + c.inThresholdFee + '/节，后¥' + c.overThresholdFee + '/节'
        }).join('；')
      }
      if (row.ruleType === 3) {
        return '满' + row.standardLessonCount + '节：结算金额×' + row.commissionRate +
          '%×个人课时÷总课时；未满：¥' + row.belowStandardLessonFee + '/节'
      }
      if (row.commissionRate != null && Number(row.commissionRate) > 0) {
        return row.ruleType === 2
          ? '结算金额 × ' + row.commissionRate + '%（退费另行登记扣减）'
          : '未结算总金额 ÷ 剩余课时 × ' + row.commissionRate + '%'
      }
      // 兼容历史固定课时费数据；编辑保存后会转换为百分比规则。
      if (row.ruleType === 1 && row.lessonFee != null && Number(row.lessonFee) > 0) {
        return '历史固定 ¥' + row.lessonFee + '/节（待改比例）'
      }
      return '待配置'
    },
    parseSpecialCycles (raw) {
      if (!raw) return []
      try {
        var list = typeof raw === 'string' ? JSON.parse(raw) : raw
        return Array.isArray(list) ? list : []
      } catch (e) {
        return []
      }
    },
    addSpecialCycle () {
      if (!Array.isArray(this.formData.specialCycles)) {
        this.$set(this.formData, 'specialCycles', [])
      }
      this.formData.specialCycles.push({ days: 30, thresholdLessons: '', inThresholdFee: '', overThresholdFee: '' })
    },
    removeSpecialCycle (index) {
      if (this.formData.specialCycles.length <= 1) return
      this.formData.specialCycles.splice(index, 1)
    },
    ruleTypeText (row) {
      if (row.ruleType === 1) return '课时提成'
      if (row.ruleType === 2) return '销售提成'
      if (row.ruleType === 3) return '包月课时提成'
      if (row.ruleType === 4) return '特殊节次套餐课时提成'
      return '未知'
    },
    async getData () {
      this.tableLoading = true
      try {
        var res = await this.apis.commission_list({
          page: this.pagination.offset,
          limit: this.pagination.limit,
          coachName: this.searchData.coachName,
          ruleType: this.searchData.ruleType,
          storeId: this.searchData.storeId,
          status: this.searchData.status
        })
        var page = res.page || {}
        this.tableData = this.expandProductTypeRows(page.list || [])
        this.pagination.total = page.totalCount || 0
      } finally {
        this.tableLoading = false
      }
    },
    page () {
      this.getData()
    },
    reset () {
      this.searchData = { coachName: '', ruleType: '', storeId: '', status: '' }
      this.pagination.offset = 1
      this.getData()
    },
    async getStoreList () {
      var res = await this.apis.store_list({ page: 1, limit: 999 })
      var list = (res.page && res.page.list) || []
      var map = {}
      var opts = list.map(function (item) {
        map[item.storeAddrId] = item.storeName
        return { value: item.storeAddrId, label: item.storeName }
      })
      this.storeMap = map
      this.searchForm[this.searchIndex(this.searchForm, '适用门店')].options = opts
      this.formCols[this.labIndex(this.formCols, '适用门店')].options = opts
    },
    async getRuleOptions () {
      var res = await this.apis.commission_options()
      var list = res.coaches || []
      var map = {}
      var opts = list.map(function (item) {
        map[item.id] = item.coachName
        return { value: item.id, label: item.coachName }
      })
      this.coachMap = map
      this.formCols[this.labIndex(this.formCols, '教练')].options = opts
      this.hasLegacyMonthlyLessonOrders = res.hasLegacyMonthlyLessonOrders === true
      var productTypeMap = {}
      var productTypeOpts = (res.productTypes || []).map(function (item) {
        productTypeMap[item.id] = item.typeName
        return { value: Number(item.id), label: item.typeName + (Number(item.status) === 0 ? '（停用）' : '') }
      })
      this.productTypeMap = productTypeMap
      this.allProductTypeOptions = productTypeOpts
      this.refreshProductTypeOptions()
    },
    refreshProductTypeOptions () {
      var type = Number(this.formData.ruleType)
      var options = this.allProductTypeOptions.filter(function (item) {
        if (type === 1) return item.value === 2
        if (type === 3) return item.value === 3
        if (type === 4) return item.value === 1 || item.value === 7
        return true
      })
      this.formCols[this.labIndex(this.formCols, '商品类型')].options = (type === 1 || type === 3 || type === 4)
        ? options : [{ value: 0, label: '全部可适用类型（默认规则）' }].concat(options)
    },
    onRuleTypeChange () {
      var type = Number(this.formData.ruleType)
      if (type === 1) {
        this.formData.productTypeIds = [2]
      } else if (type === 3) {
        this.formData.productTypeIds = [3]
      } else if (type === 4) {
        this.formData.productTypeIds = [1, 7]
        if (!Array.isArray(this.formData.specialCycles) || !this.formData.specialCycles.length) {
          this.formData.specialCycles = [{ days: 30, thresholdLessons: 16, inThresholdFee: '', overThresholdFee: '' }]
        }
      } else {
        this.formData.productTypeIds = []
      }
      this.formData.standardLessonCount = ''
      this.formData.belowStandardLessonFee = ''
      this.refreshProductTypeOptions()
    },
    openAdd () {
      this.formData = this.blankForm()
      this.refreshProductTypeOptions()
      this.elFormVisible()
    },
    elFormDetail (row) {
      var typeIds = this.csvIds(row.productTypeIdCsv, row.productTypeId)
      if (typeIds.indexOf(0) !== -1 && typeIds.length > 1) {
        this.$message.error('默认规则与指定类型规则已分组，请刷新列表后分别编辑')
        return
      }
      var form = this.blankForm()
      Object.keys(form).forEach(function (key) {
        if (row[key] !== undefined && row[key] !== null) form[key] = row[key]
      })
      // 默认范围显式回显0，提交时转换成后端既有的空数组约定。
      form.id = row.id
      form.ids = this.groupIds(row)
      form.coachIds = this.csvIds(row.coachIdCsv, row.coachId).filter(function (id) { return id > 0 })
      form.storeIds = this.csvIds(row.storeIdCsv, row.storeId).filter(function (id) { return id > 0 })
      form.productTypeIds = typeIds
      form.effectiveTime = row.effectiveTime ? this.parseTime(row.effectiveTime) : ''
      if (Number(row.ruleType) === 4) {
        var parsedCycles = this.parseSpecialCycles(row.specialCycleConfig)
        form.specialCycles = parsedCycles.length
          ? parsedCycles.map(function (c) {
            return {
              days: c.days,
              thresholdLessons: c.thresholdLessons,
              inThresholdFee: c.inThresholdFee,
              overThresholdFee: c.overThresholdFee
            }
          })
          : [{ days: 30, thresholdLessons: 16, inThresholdFee: '', overThresholdFee: '' }]
      }
      this.formData = form
      this.refreshProductTypeOptions()
      this.elFormVisible('编辑')
    },
    elFormSubmit () {
      this.$refs.elForm.$refs.ruleForm.validate((valid) => {
        if (!valid) return
        var ruleType = Number(this.formData.ruleType)
        if (ruleType !== 4) {
          var rate = Number(this.formData.commissionRate)
          if (this.formData.commissionRate === '' || !Number.isFinite(rate) || rate <= 0 || rate > 100) {
            this.$message.error('提成比例需在 0-100 之间')
            return
          }
        }
        if (ruleType === 1) {
          if (!this.formData.productTypeIds || this.formData.productTypeIds.length !== 1 || Number(this.formData.productTypeIds[0]) !== 2) {
            this.$message.error('课时提成只能选择节次套餐')
            return
          }
        }
        if (ruleType === 3) {
          var standard = Number(this.formData.standardLessonCount)
          var belowFee = Number(this.formData.belowStandardLessonFee)
          if (!Number.isInteger(standard) || standard <= 0) {
            this.$message.error('包月课达标课时必须是大于0的整数')
            return
          }
          if (this.formData.belowStandardLessonFee === '' || !Number.isFinite(belowFee) || belowFee < 0) {
            this.$message.error('未达标单节提成不能小于0')
            return
          }
          if (this.formData.productTypeIds.length !== 1 || Number(this.formData.productTypeIds[0]) !== 3) {
            this.$message.error('包月课时提成必须选择包月服务商品类型')
            return
          }
        }
        if (ruleType === 4) {
          var typeIds = this.formData.productTypeIds || []
          if (!typeIds.length || typeIds.some(function (id) { return Number(id) !== 1 && Number(id) !== 7 })) {
            this.$message.error('特殊节次套餐课时提成只能选择体验服务或特殊节次套餐（二选一或都选）')
            return
          }
          var cycles = this.formData.specialCycles || []
          if (!cycles.length) {
            this.$message.error('请至少配置一个结算周期')
            return
          }
          for (var i = 0; i < cycles.length; i++) {
            var c = cycles[i]
            var d = Number(c.days)
            var t = Number(c.thresholdLessons)
            var f1 = Number(c.inThresholdFee)
            var f2 = Number(c.overThresholdFee)
            if (!Number.isInteger(d) || d <= 0) {
              this.$message.error('第' + (i + 1) + '结算周期的天数必须为正整数')
              return
            }
            if (c.thresholdLessons === '' || !Number.isInteger(t) || t < 0) {
              this.$message.error('第' + (i + 1) + '结算周期的阶梯课节数必须为非负整数')
              return
            }
            if (c.inThresholdFee === '' || !/^\d+(\.\d{1,2})?$/.test(String(c.inThresholdFee)) || !Number.isFinite(f1) || f1 < 0) {
              this.$message.error('第' + (i + 1) + '结算周期的前Y节单价格式不正确')
              return
            }
            if (c.overThresholdFee === '' || !/^\d+(\.\d{1,2})?$/.test(String(c.overThresholdFee)) || !Number.isFinite(f2) || f2 < 0) {
              this.$message.error('第' + (i + 1) + '结算周期的超出后单价格式不正确')
              return
            }
          }
        }
        var message = this.formData.id
          ? '将整体更新这组分成规则，确定保存？'
          : '将按「教练 × 门店 × 商品类型」组合生成规则，确定保存？'
        this.$confirm(message, '提示', {
          confirmButtonText: '确定',
          cancelButtonText: '取消',
          type: 'info'
        }).then(() => {
          this.submit()
        }).catch(() => {})
      })
    },
    async submit () {
      var data = Object.assign({}, this.formData)
      delete data.specialCycles
      if (data.productTypeIds.indexOf(0) !== -1) {
        if (data.productTypeIds.length !== 1) {
          this.$message.error('默认范围不能与指定商品类型同时选择')
          return
        }
        data.productTypeIds = []
      }
      data.commissionRate = Number(data.ruleType) === 4 ? 0 : Number(data.commissionRate)
      data.lessonFee = 0
      data.standardLessonCount = Number(data.ruleType) === 3 ? Number(data.standardLessonCount) : null
      data.belowStandardLessonFee = Number(data.ruleType) === 3 ? Number(data.belowStandardLessonFee) : null
      data.specialCycleConfig = Number(data.ruleType) === 4
        ? JSON.stringify((this.formData.specialCycles || []).map(function (c) {
          return {
            days: Number(c.days),
            thresholdLessons: Number(c.thresholdLessons),
            inThresholdFee: Number(c.inThresholdFee),
            overThresholdFee: Number(c.overThresholdFee)
          }
        }))
        : null
      if (!data.effectiveTime) data.effectiveTime = null
      try {
        var res = !data.id
          ? await this.apis.commission_save(data)
          : await this.apis.commission_update(data)
        if (res && res.code === 0) {
          this.$message.success('操作成功')
          this.elFormVisible()
          this.getData()
        }
      } catch (e) { /* 失败已由响应拦截器弹错误提示 */ }
    },
    async changeStatus (row) {
      try {
        var res = await this.apis.commission_changeStatus({ id: row.id, ids: this.groupIds(row), status: row.status })
        if (res && res.code === 0) {
          this.$message.success(row.status === 1 ? '已启用' : '已停用')
        } else {
          row.status = row.status === 1 ? 0 : 1
        }
      } catch (e) {
        row.status = row.status === 1 ? 0 : 1
      }
    },
    del (row) {
      this.$confirm('确定要删除规则【' + (row.ruleName || '') + '】吗？', '提示', {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(() => {
        return this.apis.commission_delete(this.groupIds(row))
      }).then((res) => {
        if (res && res.code === 0) {
          this.$message.success('删除成功')
          this.getData()
        }
      }).catch(() => {})
    }
  }
}
</script>
