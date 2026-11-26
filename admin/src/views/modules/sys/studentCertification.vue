<template>
  <div>
    <el-form :inline="true" @submit.native.prevent>
      <el-form-item><el-input v-model="keyword" placeholder="姓名、学校前缀或完整手机号" clearable @keyup.enter.native="search" /></el-form-item>
      <el-form-item><el-select v-model="status" placeholder="认证状态" clearable><el-option v-for="item in statuses" :key="item.value" :label="item.label" :value="item.value" /></el-select></el-form-item>
      <el-form-item><el-button type="primary" @click="search">查询</el-button></el-form-item>
    </el-form>
    <el-table v-loading="loading" :data="rows" border>
      <el-table-column prop="id" label="申请ID" width="90" />
      <el-table-column prop="userId" label="会员ID" width="100" />
      <el-table-column prop="realName" label="姓名" />
      <el-table-column label="手机号" min-width="120"><template slot-scope="scope">{{maskPhone(scope.row.phone)}}</template></el-table-column>
      <el-table-column prop="schoolName" label="学校" />
      <el-table-column label="认证有效期" min-width="240"><template slot-scope="scope">{{periodText(scope.row)}}</template></el-table-column>
      <el-table-column prop="graduationDate" label="毕业日期" width="120" />
      <el-table-column label="状态" width="100"><template slot-scope="scope">{{statusLabel(scope.row.displayStatus)}}</template></el-table-column>
      <el-table-column prop="createTime" label="提交时间" width="165" />
      <el-table-column prop="reviewedAt" label="审核时间" width="165" />
      <el-table-column label="操作" width="250" fixed="right"><template slot-scope="scope">
        <el-button v-if="checkBtn('sys:studentCertification:info')" type="text" @click="open(scope.row)">{{Number(scope.row.status) === 1 ? '查看 / 审核' : '查看资料'}}</el-button>
        <el-button v-for="action in actions" v-if="canChange(scope.row, action.value)" :key="action.value" type="text" :disabled="managing" @click="changeStatus(scope.row, action)">{{action.label}}</el-button>
      </template></el-table-column>
    </el-table>
    <el-pagination style="margin-top: 20px" :current-page="page" :page-size="limit" :total="total" layout="total, prev, pager, next" @current-change="changePage" />
    <el-dialog title="学生认证资料" :visible.sync="visible" width="620px" @closed="releasePhoto">
      <el-form v-if="application" label-width="100px">
        <el-form-item label="姓名">{{application.realName}}</el-form-item>
        <el-form-item label="学校">{{application.schoolName}}</el-form-item>
        <el-form-item label="认证有效期">{{periodText(application)}}</el-form-item>
        <el-form-item label="毕业日期"><el-date-picker v-model="graduationDate" type="date" value-format="yyyy-MM-dd" :disabled="Number(application.status) !== 1 || !checkBtn('sys:studentCertification:review')" /></el-form-item>
        <el-form-item label="学生证"><div v-if="photoLoading">正在读取照片…</div><el-image v-if="photoUrl" :src="photoUrl" :preview-src-list="[photoUrl]" style="width: 400px; height: 240px" fit="contain" /><div v-if="photoError">{{photoError}}</div></el-form-item>
        <el-form-item label="审核状态">{{statusLabel(application.status)}}</el-form-item>
        <el-form-item v-if="Number(application.status) === 1 && checkBtn('sys:studentCertification:review')" label="驳回原因"><el-input v-model="rejectReason" type="textarea" maxlength="500" placeholder="驳回时必填" /></el-form-item>
        <el-form-item v-else-if="application.rejectReason" label="驳回原因">{{application.rejectReason}}</el-form-item>
        <el-form-item v-if="application.reviewerId" label="审核人ID">{{application.reviewerId}}</el-form-item>
        <el-form-item v-if="application.reviewedAt" label="审核时间">{{application.reviewedAt}}</el-form-item>
      </el-form>
      <span slot="footer">
        <el-button @click="visible = false">关闭</el-button>
        <template v-if="application && Number(application.status) === 1 && checkBtn('sys:studentCertification:review')">
          <el-button type="danger" :loading="reviewing" :disabled="reviewing" @click="review(3)">驳回</el-button>
          <el-button type="primary" :loading="reviewing" :disabled="reviewing || photoLoading || !photoUrl" @click="review(2)">审核通过</el-button>
        </template>
      </span>
    </el-dialog>
  </div>
</template>

<script>
export default {
  data() {
    return {
      keyword: '', status: '', page: 1, limit: 10, total: 0, rows: [], loading: false,
      visible: false, application: null, graduationDate: '', rejectReason: '', reviewing: false, managing: false,
      photoUrl: '', photoLoading: false, photoError: '', detailVersion: 0, listVersion: 0,
      statuses: [{ value: '1', label: '待审核' }, { value: '2', label: '已通过' }, { value: '3', label: '已驳回' }, { value: '4', label: '已过期' }, { value: '5', label: '已注销' }, { value: '6', label: '已冻结' }, { value: '7', label: '已拉黑' }],
      actions: [{ value: 'cancel', label: '注销' }, { value: 'freeze', label: '冻结' }, { value: 'enable', label: '启用' }, { value: 'blacklist', label: '拉黑' }]
    };
  },
  created() { this.load(); },
  beforeDestroy() { this.listVersion++; this.releasePhoto(); },
  methods: {
    periodText(row) { return row.certifiedDate && row.expiresDate ? row.certifiedDate + ' 至 ' + row.expiresDate + '（1年）' : '审核通过后有效1年'; },
    canChange(row, action) {
      if (!this.checkBtn('sys:studentCertification:manage') || Number(row.currentApplication) !== 1) return false;
      const status = Number(row.status);
      if (action === 'freeze') return Number(row.displayStatus) === 2;
      if (action === 'enable') return status === 6 || status === 7;
      if (action === 'blacklist') return status === 2 || status === 6;
      return status === 2 || status === 6 || status === 7;
    },
    async changeStatus(row, action) {
      if (this.managing) return;
      const note = action.value === 'enable' ? '启用后仍按原认证到期日生效。' : '操作后将停止享受学生价。';
      try { await this.$confirm('确定' + action.label + '该学生认证？' + note, '学生认证', { type: 'warning' }); }
      catch (e) { return; }
      this.managing = true;
      try {
        await this.apis.studentCertification_changeStatus({ id: row.id, action: action.value });
        this.$message.success('认证已' + action.label);
        await this.load();
      } catch (e) { this.$message.error(e.message || '状态变更失败'); }
      finally { this.managing = false; }
    },
    statusLabel(status) { const item = this.statuses.find(item => item.value === String(status)); return item ? item.label : '未认证'; },
    maskPhone(phone) { return String(phone || '').replace(/^(\d{3})\d{4}(\d{4})$/, '$1****$2'); },
    search() { this.page = 1; this.load(); },
    changePage(page) { this.page = page; this.load(); },
    async load() {
      const version = ++this.listVersion;
      this.loading = true;
      try {
        const res = await this.apis.studentCertification_list({ page: this.page, limit: this.limit, keyword: this.keyword.trim(), status: this.status });
        if (version !== this.listVersion) return;
        this.rows = res.page.list || [];
        this.total = res.page.totalCount;
      } catch (e) { if (version === this.listVersion) this.$message.error(e.message || '认证列表获取失败'); }
      finally { if (version === this.listVersion) this.loading = false; }
    },
    releasePhoto() {
      this.detailVersion++;
      if (this.photoUrl) URL.revokeObjectURL(this.photoUrl);
      this.photoUrl = '';
    },
    async open(row) {
      this.releasePhoto();
      const version = this.detailVersion;
      try {
        const res = await this.apis.studentCertification_info({ id: row.id });
        if (version !== this.detailVersion) return;
        this.application = { ...res.application, status: res.displayStatus };
        this.graduationDate = res.application.graduationDate;
        this.rejectReason = '';
        this.photoError = '';
        this.visible = true;
        this.photoLoading = true;
        try {
          const image = await this.apis.studentCertification_photo({ id: row.id });
          if (version !== this.detailVersion) return;
          if (!image.data || image.data.type.indexOf('image/') !== 0) throw new Error('照片读取失败，请重新打开资料');
          this.photoUrl = URL.createObjectURL(image.data);
        } catch (e) { if (version === this.detailVersion) this.photoError = e.message || '照片读取失败'; }
        finally { if (version === this.detailVersion) this.photoLoading = false; }
      } catch (e) { this.$message.error(e.message || '认证资料获取失败'); }
    },
    async review(status) {
      if (this.reviewing) return;
      if (status === 3 && !this.rejectReason.trim()) { this.$message.error('请填写驳回原因'); return; }
      if (status === 2 && !this.graduationDate) { this.$message.error('请确认毕业日期'); return; }
      this.reviewing = true;
      try {
        await this.apis.studentCertification_review({ id: this.application.id, status, graduationDate: this.graduationDate, rejectReason: this.rejectReason.trim() });
        this.$message.success(status === 2 ? '认证已通过' : '认证已驳回');
        this.visible = false;
        await this.load();
      } catch (e) { this.$message.error(e.message || '审核失败，请刷新后重试'); }
      finally { this.reviewing = false; }
    }
  }
};
</script>
