import Commission from '@/views/modules/sys/commission.vue'

function context () {
  var ctx = Object.assign({}, Commission.methods)
  Object.assign(ctx, Commission.data.call(ctx))
  ctx.labIndex = (cols, label) => cols.findIndex(col => col.label === label)
  ctx.elFormVisible = jest.fn()
  ctx.$message = { success: jest.fn(), error: jest.fn() }
  return ctx
}

describe('商品类型默认分成规则', () => {
  it('从类型主数据加载选项，包月自动选择包月服务', async () => {
    var ctx = context()
    ctx.apis = { commission_options: () => Promise.resolve({
      coaches: [],
      productTypes: [{ id: 2, typeName: '节次套餐' }, { id: 3, typeName: '包月服务' }, { id: 7, typeName: '新增类型' }],
      hasLegacyMonthlyLessonOrders: false
    }) }
    await ctx.getRuleOptions()
    expect(ctx.formCols[ctx.labIndex(ctx.formCols, '商品类型')].options.map(x => x.value)).toEqual([0, 2, 7])
    ctx.formData.ruleType = 3
    ctx.onRuleTypeChange()
    expect(ctx.formData.productTypeIds).toEqual([3])
    expect(ctx.formCols[ctx.labIndex(ctx.formCols, '商品类型')].options.map(x => x.value)).toEqual([3])
  })

  it('历史按节包月订单存在时允许维护类型兼容规则', () => {
    var ctx = context()
    ctx.hasLegacyMonthlyLessonOrders = true
    ctx.allProductTypeOptions = [{ value: 2 }, { value: 3 }]
    ctx.refreshProductTypeOptions()
    expect(ctx.formCols[ctx.labIndex(ctx.formCols, '商品类型')].options.map(x => x.value)).toEqual([0, 2, 3])
  })

  it('编辑回显类型及整组ID，全部门店用空数组表达', () => {
    var ctx = context()
    ctx.elFormDetail({ id: 10, idCsv: '10,11', coachIdCsv: '1,2', storeIdCsv: '0', productTypeIdCsv: '2,4' })
    expect(ctx.formData.ids).toEqual([10, 11])
    expect(ctx.formData.productTypeIds).toEqual([2, 4])
    expect(ctx.formData.storeIds).toEqual([])
    expect(ctx.formData.productIds).toBeUndefined()
  })

  it('提交类型ID和包月参数，不发送具体商品ID', async () => {
    var ctx = context()
    ctx.getData = jest.fn()
    Object.assign(ctx.formData, { ruleType: 3, productTypeIds: [3], standardLessonCount: '10', commissionRate: '40', belowStandardLessonFee: '50' })
    var submitted
    ctx.apis = { commission_save: data => { submitted = data; return Promise.resolve({ code: 0 }) } }
    await ctx.submit()
    expect(submitted.productTypeIds).toEqual([3])
    expect(submitted.productIds).toBeUndefined()
    expect(submitted.standardLessonCount).toBe(10)
    expect(submitted.belowStandardLessonFee).toBe(50)
    expect(submitted.commissionRate).toBe(40)
  })

  it('非法金额在提交前拦截', () => {
    var ctx = context()
    ctx.$refs = { elForm: { $refs: { ruleForm: { validate: fn => fn(true) } } } }
    ctx.$confirm = jest.fn()
    ctx.formData.commissionRate = 'abc'
    ctx.elFormSubmit()
    expect(ctx.$confirm).not.toHaveBeenCalled()
    expect(ctx.$message.error).toHaveBeenCalled()
  })

  it('默认规则显式回显并保持默认范围提交', async () => {
    var ctx = context()
    ctx.getData = jest.fn()
    ctx.elFormDetail({ id: 10, idCsv: '10,11', coachIdCsv: '1,2', storeIdCsv: '0', productTypeIdCsv: '0' })
    expect(ctx.formData.productTypeIds).toEqual([0])
    var submitted
    ctx.apis = { commission_update: data => { submitted = data; return Promise.resolve({ code: 0 }) } }
    await ctx.submit()
    expect(submitted.productTypeIds).toEqual([])
    expect(ctx.formData.productTypeIds).toEqual([0])
  })

  it('拒绝旧列表混合回显，以及默认范围和指定类型混合提交', async () => {
    var ctx = context()
    ctx.elFormDetail({ id: 10, productTypeIdCsv: '0,1,2,4,6' })
    expect(ctx.elFormVisible).not.toHaveBeenCalled()
    ctx.formData.productTypeIds = [0, 2]
    ctx.apis = { commission_save: jest.fn() }
    await ctx.submit()
    expect(ctx.apis.commission_save).not.toHaveBeenCalled()
    expect(ctx.$message.error).toHaveBeenCalled()
  })

  it('列表按类型展示并保持合并行', () => {
    var ctx = context()
    var rows = ctx.expandProductTypeRows([{ id: 10, productTypeNameCsv: '节次套餐、体验服务' }])
    expect(rows.map(x => x.productTypeName)).toEqual(['节次套餐', '体验服务'])
    expect(ctx.spanMethod({ row: rows[0], columnIndex: 1 })).toEqual([2, 1])
    expect(ctx.spanMethod({ row: rows[1], columnIndex: 1 })).toEqual([0, 0])
    expect(ctx.spanMethod({ row: rows[1], columnIndex: 4 })).toEqual([1, 1])
  })
})
