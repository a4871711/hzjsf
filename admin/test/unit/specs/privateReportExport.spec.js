import { collectReportRows, reportWorkbook } from '@/utils/private-report-export'

describe('private report export', () => {
  it('reads all pages sequentially with a captured filter, including server-clamped pages', async () => {
    const filters = { storeId: '7', beginDate: '2026-10-01', endDate: '2026-10-29' }
    const fetchPage = jest.fn(p => {
      filters.storeId = 'changed'
      return Promise.resolve({ code: 0, page: { totalCount: 3, list: [{ id: p.page }] } })
    })
    expect(await collectReportRows(fetchPage, filters)).toEqual([{ id: 1 }, { id: 2 }, { id: 3 }])
    expect(fetchPage.mock.calls.map(call => call[0].storeId)).toEqual(['7', '7', '7'])
    expect(fetchPage.mock.calls.map(call => call[0].limit)).toEqual([200, 200, 200])
  })

  it('returns empty results without downloading a partial file', async () => {
    expect(await collectReportRows(() => Promise.resolve({ page: { totalCount: 0, list: [] } }), {})).toEqual([])
  })

  it('rejects invalid, unauthorized, oversized and incomplete responses', async () => {
    for (const res of [{}, { code: 401, page: { totalCount: 0, list: [] } },
      { page: { totalCount: 20001, list: [] } }, { page: { totalCount: 1, list: [] } }]) {
      await expect(collectReportRows(() => Promise.resolve(res), {})).rejects.toBeInstanceOf(Error)
    }
  })

  it('stops on failure, changed totals and cancellation', async () => {
    await expect(collectReportRows(() => Promise.reject(new Error('network')), {})).rejects.toEqual(new Error('network'))
    let count = 0
    await expect(collectReportRows(() => Promise.resolve({ page: { totalCount: ++count + 1, list: [{}] } }), {})).rejects.toEqual(new Error('报表数据已变化，请重新导出'))
    const fetchPage = jest.fn()
    await expect(collectReportRows(fetchPage, {}, () => true)).rejects.toEqual(new Error('导出已取消'))
    expect(fetchPage).not.toHaveBeenCalled()
  })

  it('preserves long identifiers, zero, formatted status and pending amounts; excludes operations', () => {
    const result = reportWorkbook([
      { label: '订单', prop: 'id' }, { label: '金额', prop: 'amount' },
      { label: '状态', prop: 'status', formatter: () => '待核对' },
      { label: '空值', prop: 'missing' }, { label: '操作', type: 'button' }
    ], [{ id: '12345678901234567890', amount: 0 }], 'report')
    expect(result.header).toEqual(['订单', '金额', '状态', '空值'])
    expect(result.data).toEqual([['12345678901234567890', 0, '待核对', '']])
  })
})
