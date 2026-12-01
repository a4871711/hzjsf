<template>
  <div class="mini-login-log">
    <el-form :inline="true" :model="filters" size="small" @submit.native.prevent="search">
      <el-form-item>
        <el-input v-model.trim="filters.phone" placeholder="手机号" clearable @keyup.enter.native="search" />
      </el-form-item>
      <el-form-item>
        <el-input v-model.trim="filters.nickname" placeholder="昵称" clearable @keyup.enter.native="search" />
      </el-form-item>
      <el-form-item>
        <el-select v-model="filters.loginType" placeholder="登录类型" clearable style="width: 140px">
          <el-option :value="1" label="首次登录" />
          <el-option :value="2" label="重新登录" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="yyyy-MM-dd"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          clearable
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="search">搜索</el-button>
        <el-button @click="reset">重置</el-button>
        <el-button type="success" icon="el-icon-download" :loading="exporting" @click="exportData">导出Excel</el-button>
      </el-form-item>
    </el-form>

    <el-table
      v-loading="loading"
      :data="tableData"
      border
      size="medium"
      empty-text="暂无登录日志"
      :header-cell-style="{ backgroundColor: '#f5f7fa', fontWeight: 'bold', color: '#909399' }"
    >
      <el-table-column prop="userId" label="会员ID" width="110" align="center" />
      <el-table-column prop="nickname" label="昵称" min-width="140" show-overflow-tooltip>
        <template slot-scope="scope">{{ scope.row.nickname || '—' }}</template>
      </el-table-column>
      <el-table-column prop="phone" label="手机号" width="140" align="center">
        <template slot-scope="scope">{{ scope.row.phone || '—' }}</template>
      </el-table-column>
      <el-table-column prop="openId" label="openId" min-width="220" show-overflow-tooltip>
        <template slot-scope="scope">{{ scope.row.openId || '—' }}</template>
      </el-table-column>
      <el-table-column label="登录类型" width="120" align="center">
        <template slot-scope="scope">
          <el-tag :type="Number(scope.row.loginType) === 1 ? 'success' : 'primary'" size="mini">
            {{ loginTypeText(scope.row.loginType) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="ip" label="登录IP" width="150" align="center">
        <template slot-scope="scope">{{ scope.row.ip || '—' }}</template>
      </el-table-column>
      <el-table-column label="登录时间" width="180" align="center">
        <template slot-scope="scope">{{ formatTime(scope.row.loginTime) }}</template>
      </el-table-column>
    </el-table>

    <el-pagination
      class="pagination"
      :current-page="page"
      :page-size="limit"
      :total="total"
      :page-sizes="[10, 20, 50, 100]"
      layout="total, sizes, prev, pager, next, jumper"
      @current-change="changePage"
      @size-change="changeSize"
    />
  </div>
</template>

<script>
export default {
  data() {
    return {
      filters: {
        phone: '',
        nickname: '',
        loginType: ''
      },
      dateRange: [],
      tableData: [],
      loading: false,
      exporting: false,
      page: 1,
      limit: 10,
      total: 0,
      requestSeq: 0
    }
  },
  mounted() {
    this.getData()
  },
  beforeDestroy() {
    this.requestSeq++
  },
  methods: {
    search() {
      this.page = 1
      this.getData()
    },
    reset() {
      this.filters = {
        phone: '',
        nickname: '',
        loginType: ''
      }
      this.dateRange = []
      this.search()
    },
    changePage(page) {
      this.page = page
      this.getData()
    },
    changeSize(limit) {
      this.limit = limit
      this.search()
    },
    loginTypeText(type) {
      if (Number(type) === 1) return '首次登录'
      if (Number(type) === 2) return '重新登录'
      return '—'
    },
    formatTime(val) {
      if (!val) return '—'
      return this.parseTime ? this.parseTime(val) : val
    },
    buildFilterParams() {
      const params = {
        phone: this.filters.phone,
        nickname: this.filters.nickname,
        loginType: this.filters.loginType
      }
      if (this.dateRange && this.dateRange.length === 2) {
        params.startTime = this.dateRange[0] + ' 00:00:00'
        params.endTime = this.dateRange[1] + ' 23:59:59'
      }
      return params
    },
    async getData() {
      const seq = ++this.requestSeq
      this.loading = true
      try {
        const params = Object.assign({ page: this.page, limit: this.limit }, this.buildFilterParams())
        const res = await this.apis.miniLoginLog_list(params)
        if (seq !== this.requestSeq) return
        if (res && res.code === 0 && res.page) {
          this.tableData = res.page.list || []
          this.total = res.page.totalCount || 0
        } else {
          this.tableData = []
          this.total = 0
        }
      } catch (e) {
        if (seq !== this.requestSeq) return
        this.tableData = []
        this.total = 0
        this.$message.error((e && (e.msg || e.message)) || '登录日志加载失败')
      } finally {
        if (seq === this.requestSeq) this.loading = false
      }
    },
    async exportData() {
      if (this.exporting) {
        this.$message.warning('正在导出，请勿重复操作')
        return
      }
      this.exporting = true
      try {
        const response = await this.apis.miniLoginLog_export(this.buildFilterParams())
        const contentType = (response.headers && response.headers['content-type']) || ''
        if (contentType.indexOf('application/json') !== -1) {
          throw new Error('后端未返回 Excel 文件')
        }
        const disposition = (response.headers && response.headers['content-disposition']) || ''
        let fileName = '小程序登录日志.xlsx'
        const utf8Match = /filename\*=UTF-8''([^;]+)/i.exec(disposition)
        const legacyMatch = /filename="?([^";]+)"?/i.exec(disposition)
        if (utf8Match) {
          fileName = decodeURIComponent(utf8Match[1])
        } else if (legacyMatch) {
          fileName = legacyMatch[1]
        }
        const blob = new Blob([response.data], {
          type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
        })
        const downloadUrl = window.URL.createObjectURL(blob)
        const link = document.createElement('a')
        link.href = downloadUrl
        link.download = fileName
        document.body.appendChild(link)
        link.click()
        document.body.removeChild(link)
        window.URL.revokeObjectURL(downloadUrl)
        this.$message.success('导出成功')
      } catch (e) {
        this.$message.error('导出失败，请稍后重试')
      } finally {
        this.exporting = false
      }
    }
  }
}
</script>

<style scoped>
.mini-login-log .pagination {
  margin-top: 16px;
  text-align: right;
}
</style>
