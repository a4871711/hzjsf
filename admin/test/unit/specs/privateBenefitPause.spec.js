import Vue from 'vue'
import MemberBenefit from '@/views/modules/sys/memberBenefit.vue'

describe('私教合同按自然日请假', () => {
  let vm
  let now
  beforeEach(() => {
    now = jest.spyOn(Date, 'now').mockImplementation(() => Date.parse('2026-10-29T14:00:00+08:00'))
    vm = new Vue(MemberBenefit)
    vm.apis = { memberBenefit_batchStartPause: jest.fn(() => Promise.resolve({ code: 0 })) }
    vm.$message = { warning: jest.fn(), error: jest.fn(), success: jest.fn() }
    vm.$confirm = jest.fn(() => Promise.resolve())
    vm.clearSelection = jest.fn()
    vm.getData = jest.fn()
    vm.pauseDialog.benefitIds = [1]
  })
  afterEach(() => { now.mockRestore(); vm.$destroy() })

  it('29日至31日包含首尾，共3天；同日计1天', () => {
    expect(vm.pauseDays(['2026-10-29', '2026-10-31'])).toBe(3)
    expect(vm.pauseDays(['2026-10-29', '2026-10-29'])).toBe(1)
    expect(vm.pauseDays(['2026-12-31', '2027-01-02'])).toBe(3)
  })

  it('今天已过零点仍可提交当天开始的请假', async () => {
    vm.pauseDialog.range = ['2026-10-29', '2026-10-31']
    await vm.submitPause()
    expect(vm.apis.memberBenefit_batchStartPause).toHaveBeenCalledWith({
      benefitIds: [1], pauseStartsAt: '2026-10-29', pauseEndsAt: '2026-10-31'
    })
    expect(vm.$confirm.mock.calls[0][0]).toContain('3 天')
    expect(vm.$message.error).not.toHaveBeenCalled()
  })

  it('允许只请今天一天', async () => {
    vm.pauseDialog.range = ['2026-10-29', '2026-10-29']
    await vm.submitPause()
    expect(vm.apis.memberBenefit_batchStartPause).toHaveBeenCalled()
    expect(vm.$confirm.mock.calls[0][0]).toContain('1 天')
  })

  it('拒绝过去日期和倒置范围', async () => {
    vm.pauseDialog.range = ['2026-10-28', '2026-10-31']
    await vm.submitPause()
    vm.pauseDialog.range = ['2026-10-31', '2026-10-29']
    await vm.submitPause()
    expect(vm.apis.memberBenefit_batchStartPause).not.toHaveBeenCalled()
  })
})
