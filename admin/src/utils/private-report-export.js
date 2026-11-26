const PAGE_SIZE = 200
const MAX_ROWS = 20000

// Sequential bounded reads reuse the report endpoint's server-side access scope.
export async function collectReportRows (fetchPage, filters, cancelled = () => false) {
  const params = Object.assign({}, filters)
  const rows = []
  let expectedTotal
  for (let page = 1; page <= MAX_ROWS + 1; page++) {
    if (cancelled()) throw new Error('导出已取消')
    const res = await fetchPage(Object.assign({}, params, { page, limit: PAGE_SIZE }))
    if (cancelled()) throw new Error('导出已取消')
    const result = res && res.page
    const total = result && Number(result.totalCount)
    if ((res && res.code != null && Number(res.code) !== 0) || !result || !Array.isArray(result.list) || !Number.isInteger(total) || total < 0) {
      throw new Error('报表数据获取失败，请重新登录或重试')
    }
    if (total > MAX_ROWS) throw new Error('单次最多导出20000条，请缩小日期或门店范围')
    if (expectedTotal != null && expectedTotal !== total) throw new Error('报表数据已变化，请重新导出')
    expectedTotal = total
    rows.push(...result.list)
    if (rows.length > total || (rows.length < total && result.list.length === 0)) {
      throw new Error('报表分页数据不完整，请重新导出')
    }
    if (rows.length === total) return rows
  }
  throw new Error('报表分页数据异常')
}

export function reportWorkbook (columns, rows, filename) {
  const fields = columns.filter(col => col.prop && col.type !== 'button')
  return {
    header: fields.map(col => col.label),
    data: rows.map(row => fields.map(col => {
      const value = col.formatter ? col.formatter(row) : row[col.prop]
      return value == null ? '' : value
    })),
    filename,
    autoWidth: true,
    bookType: 'xlsx'
  }
}

export async function downloadReport (columns, rows, filename) {
  const excel = await import('@/mixins/Export2Excel')
  excel.export_json_to_excel(reportWorkbook(columns, rows, filename))
}
