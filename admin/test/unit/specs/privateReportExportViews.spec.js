import Vue from 'vue'
import Report from '@/views/modules/sys/privateReport.vue'
import Settlement from '@/views/modules/sys/privateSettlement.vue'
import { downloadReport } from '@/utils/private-report-export'

jest.mock('@/utils/private-report-export', () => {
  const actual = require.requireActual('@/utils/private-report-export')
  return Object.assign({}, actual, { downloadReport: jest.fn(() => Promise.resolve()) })
})

describe('report export actions', () => {
  let vm
  afterEach(() => { if (vm) vm.$destroy(); downloadReport.mockClear() })
  function setup (component) {
    vm = new Vue(component)
    vm.dateRange = ['2026-10-01', '2026-10-29']
    vm.$message = { error: jest.fn(), warning: jest.fn() }
    return jest.fn(() => Promise.resolve({ code: 0, page: { totalCount: 1, list: [{ orderNo: '001' }] } }))
  }

  it('exports each sales/consumption tab and overview with the selected filter', async () => {
    const fetch = setup(Report)
    vm.apis = { privateReport_summary: jest.fn(() => Promise.resolve({ summary: { salesOrderCount: 1 } })) }
    vm.filters.storeId = '18'
    for (const [tab, api] of [['store', 'storeReport'], ['coach', 'coachReport'], ['course', 'courseReport'], ['detail', 'detailReport'], ['abnormal', 'abnormalList']]) {
      vm.apis['privateReport_' + api] = fetch
      vm.activeTab = tab
      await vm.exportReport()
      expect(fetch.mock.calls[fetch.mock.calls.length - 1][0].storeId).toBe('18')
    }
    vm.activeTab = 'summary'
    await vm.exportReport()
    expect(downloadReport).toHaveBeenCalledTimes(6)
    expect(vm.exporting).toBe(false)
  })

  it('exports all six settlement tabs using their own columns and endpoints', async () => {
    const fetch = setup(Settlement)
    vm.checkBtn = () => false
    vm.apis = {}
    for (const tab of vm.tabs) {
      vm.apis['privateSettlement_' + tab.value] = fetch
      vm.activeTab = tab.value
      await vm.exportReport()
      const args = downloadReport.mock.calls[downloadReport.mock.calls.length - 1]
      expect(args[0].some(col => col.prop)).toBe(true)
      expect(args[2]).toContain(tab.label)
    }
    expect(downloadReport).toHaveBeenCalledTimes(6)
    expect(vm.$message.error).not.toHaveBeenCalled()
  })
})
