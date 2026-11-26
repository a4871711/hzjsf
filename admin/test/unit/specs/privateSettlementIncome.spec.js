import Vue from 'vue'
import Settlement from '@/views/modules/sys/privateSettlement.vue'

describe('其它收入修改', () => {
  let vm
  beforeEach(() => {
    vm = new Vue(Settlement)
    vm.apis = { privateSettlement_saveIncomeAdjustment: jest.fn(() => Promise.resolve({ code: 0 })) }
    vm.$message = { warning: jest.fn(), error: jest.fn(), success: jest.fn() }
    vm.loadPage = jest.fn()
  })
  afterEach(() => vm.$destroy())
  const row = { id: 9, version: 2, coachId: 42, storeId: 79, coachName: '教练', subsidy: 500, otherAmount: -300, remark: '原备注' }
  it('回填原值，保存修改并刷新列表，不直接改变原行', async () => {
    vm.editIncome(row)
    expect(vm.incomeForm.otherAmount).toBe('-300.00')
    vm.incomeForm.subsidy = '600'
    await vm.saveIncome()
    expect(vm.apis.privateSettlement_saveIncomeAdjustment.mock.calls[0][0]).toMatchObject({ id: 9, expectedVersion: 2, subsidy: '600' })
    expect(row.subsidy).toBe(500)
    expect(vm.loadPage).toHaveBeenCalled()
    expect(vm.incomeVisible).toBe(false)
  })
  it('缺少结算门店时不能提交', async () => {
    vm.editIncome(Object.assign({}, row, { storeId: null }))
    await vm.saveIncome()
    expect(vm.apis.privateSettlement_saveIncomeAdjustment).not.toHaveBeenCalled()
    expect(vm.$message.warning).toHaveBeenCalledWith('请选择结算门店')
  })
  it('允许将误录金额全部清零', async () => {
    vm.editIncome(row)
    vm.incomeFields.forEach(field => { vm.incomeForm[field.key] = '0' })
    await vm.saveIncome()
    expect(vm.apis.privateSettlement_saveIncomeAdjustment).toHaveBeenCalled()
  })
  it('失败后保留表单和请求编号供重试', async () => {
    vm.editIncome(row)
    const requestNo = vm.incomeForm.requestNo
    vm.apis.privateSettlement_saveIncomeAdjustment.mockImplementation(() => Promise.reject(new Error('失败')))
    await vm.saveIncome()
    expect(vm.incomeVisible).toBe(true)
    expect(vm.incomeForm.requestNo).toBe(requestNo)
    expect(vm.incomeLoading).toBe(false)
  })
})
