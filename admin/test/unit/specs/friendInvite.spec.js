import Vue from 'vue'
import http from '@/utils/httpRequest'
import FriendInvite from '@/views/modules/sys/friendInvite.vue'

jest.mock('@/utils/httpRequest', () => jest.fn())

describe('好友有礼详情加载失败与重试', () => {
  let vm
  beforeEach(() => {
    http.mockReset()
    http.adornUrl = url => url
    http.adornParams = params => params
    http.adornData = data => data
    vm = new Vue(FriendInvite)
    vm.$message = { success: jest.fn() }
  })
  afterEach(() => vm.$destroy())

  function reply(config) {
    if (config.url.endsWith('/info')) return Promise.reject(new Error('操作有误'))
    return Promise.resolve({ code: 0, list: [] })
  }
  function activity(id) {
    return { id, title: '原活动', status: 1, participantCount: 2,
      tiers: [{ thresholdCount: 1, rewardDays: 2, couponId: 7, couponSource: 'mk', couponQuantity: 1 }] }
  }

  it('编辑失败后解除加载，同时禁止把空白表单另存成新活动', async () => {
    http.mockImplementation(reply)
    await vm.open({ id: 1 })
    expect(vm.editing).toBe(false)
    expect(vm.detailFailed).toBe(true)
    expect(vm.editingId).toBe(1)
    expect(vm.dialogError).toBe('操作有误')
    vm.form.tiers[0].rewardDays = 2
    await vm.save()
    expect(http.mock.calls.some(([config]) => config.url.endsWith('/save'))).toBe(false)
  })

  it('重新加载恢复原活动、来源和已参与的档位锁定状态', async () => {
    http.mockImplementation(reply)
    await vm.open({ id: 1 })
    http.mockImplementation(config => Promise.resolve(config.url.endsWith('/info')
      ? { code: 0, activity: activity(config.params.id) } : { code: 0, list: [] }))
    await vm.retryDetail()
    expect(vm.form.id).toBe(1)
    expect(vm.detailFailed).toBe(false)
    expect(vm.editing).toBe(false)
    expect(vm.frozen).toBe(true)
    expect(vm.form.tiers[0].couponKey).toBe('mk:7')
  })

  it('旧请求晚到的失败不会覆盖后来打开的活动', async () => {
    let rejectFirst
    http.mockImplementation(config => {
      if (!config.url.endsWith('/info')) return Promise.resolve({ code: 0, list: [] })
      if (config.params.id === 1) return new Promise((resolve, reject) => { rejectFirst = reject })
      return Promise.resolve({ code: 0, activity: activity(2) })
    })
    const first = vm.open({ id: 1 })
    await vm.open({ id: 2 })
    rejectFirst(new Error('过期请求失败'))
    await first
    expect(vm.form.id).toBe(2)
    expect(vm.detailFailed).toBe(false)
    expect(vm.dialogError).toBe('')
  })

  it('主动新建时清除编辑失败状态，可以正常提交新活动', async () => {
    http.mockImplementation(reply)
    await vm.open({ id: 1 })
    await vm.open()
    vm.form.tiers[0].rewardDays = 2
    await vm.save()
    expect(vm.editingId).toBe(null)
    expect(vm.detailFailed).toBe(false)
    expect(http.mock.calls.some(([config]) => config.url.endsWith('/save') && config.data.id === null)).toBe(true)
  })
})
