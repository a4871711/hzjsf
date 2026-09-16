<template>
  <div>
    <div class="page-head">
      <h2 class="page-title">私教合同</h2>
      <p class="page-sub">新合同支付成功满7天生效；期间首次完成上课则提前生效，有效期从生效时间起算。待生效时可预约，生效后可请假。</p>
      <p class="page-sub">包多月按购买时的多周期配置结算，不能批量增减课时或有效期；不限总课次的合同仍保留实际上课量。</p>
    </div>

    <!-- 顶部统计卡:取 list 返回的 stat -->
    <el-row :gutter="12" class="stat-row">
      <el-col :span="4">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-num" style="color:#67C23A">{{ stat.activeCount || 0 }}</div>
          <div class="stat-label">生效中权益 · 待生效 {{ stat.pendingCount || 0 }}</div>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-num" style="color:#409EFF">{{ stat.pausedCount || 0 }}</div>
          <div class="stat-label">请假中</div>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-num" style="color:#909399">{{ stat.usedUpCount || 0 }}</div>
          <div class="stat-label">已用完</div>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-num" style="color:#E6A23C">{{ stat.expiredCount || 0 }}</div>
          <div class="stat-label">已过期</div>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-num" style="color:#F56C6C">{{ stat.refundedCount || 0 }}</div>
          <div class="stat-label">已退款</div>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-num" style="color:#409EFF">{{ stat.totalRemainingLessons || 0 }}</div>
          <div class="stat-label">总剩余课时</div>
        </el-card>
      </el-col>
    </el-row>

    <r-search ref="search" :searchData="searchData" :searchForm="searchForm" :searchHandle="searchHandle" />
    <r-table
      ref="benefitTable"
      :isSelection="true"
      :isHandle="true"
      :isPagination="true"
      :tableData="tableData"
      :tableCols="tableCols"
      :tablePage="pagination"
      :loading="tableLoading"
      :tableHandles="tableHandles"
      @select="tableSelect"
      @selectAll="tableSelect"
      @refresh="page()" />

    <el-dialog
      :title="validityDialog.operation === 'increase' ? '批量增加有效期' : '批量减少有效期'"
      :visible.sync="validityDialog.show"
      width="460px"
      :close-on-click-modal="false">
      <el-form label-width="100px">
        <el-form-item label="调整天数">
          <el-input-number v-model="validityDialog.days" :min="1" :max="36500" :step="1" controls-position="right" />
          <span class="unit-text">天</span>
        </el-form-item>
        <div class="dialog-tip">将按每条选中权益当前的到期时间逐条增加或减少，不会统一改成同一个日期。</div>
      </el-form>
      <span slot="footer">
        <el-button @click="validityDialog.show = false">取消</el-button>
        <el-button type="primary" @click="submitValidity">确定</el-button>
      </span>
    </el-dialog>

    <el-dialog
      :title="lessonDialog.operation === 'increase' ? '批量增加总课时' : '批量减少总课时'"
      :visible.sync="lessonDialog.show"
      width="460px"
      :close-on-click-modal="false">
      <el-form label-width="100px">
        <el-form-item label="调整课时">
          <el-input-number v-model="lessonDialog.lessons" :min="1" :max="100000" :step="1" controls-position="right" />
          <span class="unit-text">节</span>
        </el-form-item>
        <div class="dialog-tip" v-if="lessonDialog.operation === 'increase'">每条权益的总课时和剩余课时将同时增加。</div>
        <div class="dialog-tip" v-else>只扣减剩余可约课时；任一权益剩余不足时，整批取消。</div>
      </el-form>
      <span slot="footer">
        <el-button @click="lessonDialog.show = false">取消</el-button>
        <el-button type="primary" @click="submitLessons">确定</el-button>
      </span>
    </el-dialog>

    <el-dialog
      title="批量变更门店"
      :visible.sync="storeDialog.show"
      width="460px"
      :close-on-click-modal="false">
      <el-form label-width="100px">
        <el-form-item label="目标门店">
          <el-select v-model="storeDialog.storeAddrId" filterable clearable placeholder="请选择目标门店" style="width: 280px">
            <el-option v-for="item in storeOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <div class="dialog-tip">同步变更合同和购买记录的门店，已有预约仍保留原上课门店。</div>
      </el-form>
      <span slot="footer">
        <el-button @click="storeDialog.show = false">取消</el-button>
        <el-button type="primary" @click="submitStore">确定</el-button>
      </span>
    </el-dialog>

    <el-dialog
      title="批量变更服务人"
      :visible.sync="coachDialog.show"
      width="520px"
      :close-on-click-modal="false">
      <el-form label-width="100px">
        <el-form-item label="所属服务人">
          <el-select
            v-model="coachDialog.coachId"
            filterable
            remote
            clearable
            reserve-keyword
            :remote-method="searchCoachOptions"
            :loading="coachOptionLoading"
            placeholder="输入姓名、手机号或ID搜索；清空表示取消指定"
            style="width: 350px">
            <el-option
              v-for="item in coachOptions"
              :key="item.id"
              :label="coachOptionLabel(item)"
              :value="item.id" />
          </el-select>
        </el-form-item>
        <div class="dialog-tip">服务人必须在所选权益的当前所属门店任职；已有预约的实际授课教练不受影响。</div>
      </el-form>
      <span slot="footer">
        <el-button @click="coachDialog.show = false">取消</el-button>
        <el-button type="primary" @click="submitCoach">确定</el-button>
      </span>
    </el-dialog>

    <!-- 权益详情抽屉:课时四态 + 来源订单 -->
    <el-drawer title="权益详情" :visible.sync="detailVisible" size="560px" :append-to-body="true">
      <div class="detail-wrap" v-if="detail">
        <div class="detail-section-title">权益信息</div>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">权益编号</span>{{ detail.benefitNo || '—' }}</el-col>
          <el-col :span="12"><span class="lab">课程状态</span><span v-html="statusTag(detail.status, detail.activationPending)"></span></el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">会员</span>{{ detail.memberName || '—' }}</el-col>
          <el-col :span="12"><span class="lab">手机号</span>{{ detail.memberMobile || '—' }}</el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="8"><span class="lab">私教商品</span>{{ detail.productName || '—' }}</el-col>
          <el-col :span="8"><span class="lab">所属门店</span>{{ detail.storeName || '—' }}</el-col>
          <el-col :span="8"><span class="lab">服务人</span>{{ detail.coachName || '未指定' }}</el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="24"><span class="lab">来源订单</span>{{ detail.orderNo || '—' }}</el-col>
        </el-row>

        <div class="detail-section-title">{{ Number(detail.lessonLimitType) === 2 ? '不限总课次 · 实际上课记录' : '课时账本（总 = 已用 + 冻结 + 剩余）' }}</div>
        <el-row class="detail-row lesson-row">
          <el-col :span="6"><div class="lesson-num">{{ Number(detail.lessonLimitType) === 2 ? '不限' : detail.totalLessons }}</div><div class="lesson-lab">总课时</div></el-col>
          <el-col :span="6"><div class="lesson-num" style="color:#909399">{{ detail.usedLessons }}</div><div class="lesson-lab">已用</div></el-col>
          <el-col :span="6"><div class="lesson-num" style="color:#E6A23C">{{ detail.frozenLessons }}</div><div class="lesson-lab">冻结</div></el-col>
          <el-col :span="6"><div class="lesson-num" style="color:#67C23A">{{ Number(detail.lessonLimitType) === 2 ? '不限' : detail.remainingLessons }}</div><div class="lesson-lab">剩余</div></el-col>
        </el-row>

        <div class="detail-section-title">时间</div>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">购买时间</span>{{ detail.purchasedAt || '—' }}</el-col>
          <el-col :span="12"><span class="lab">{{ Number(detail.activationPending) === 1 ? '预计生效' : '生效时间' }}</span>{{ detail.effectiveAt || '—' }}</el-col>
          <el-col :span="12"><span class="lab">到期时间</span>{{ detail.expireAt || '长期有效' }}</el-col>
        </el-row>
        <el-row class="detail-row" v-if="Number(detail.status) === 5">
          <el-col :span="24"><span class="lab">请假开始</span>{{ detail.pauseStartedAt || '—' }}（结束请假后自动顺延到期时间）</el-col>
        </el-row>
      </div>
    </el-drawer>
  </div>
</template>

<script>
export default {
  components: {},
  data() {
    return {
      tableLoading: false,
      stat: {},
      selectList: [],
      storeOptions: [],
      searchData: {
        memberKeyword: '',
        productKeyword: '',
        productTypeId: '',
        storeId: '',
        status: ''
      },
      searchForm: [
        { type: "input", placeholder: "会员姓名/手机号", prop: "memberKeyword", width: 200 },
        { type: "input", placeholder: "私教商品", prop: "productKeyword", width: 180 },
        { type: "select", placeholder: "所属门店", prop: "storeId", width: 180, options: [] },
        { type: "select", placeholder: "课程状态", prop: "status", width: 160, options: [
          { value: 6, label: '待生效' },
          { value: 1, label: '生效中' },
          { value: 2, label: '已用完' },
          { value: 3, label: '已过期' },
          { value: 4, label: '已退款' },
          { value: 5, label: '请假中' }
        ] },
        { type: 'select', placeholder: '商品类型', prop: 'productTypeId', width: 150, options: [] },
      ],
      searchHandle: [
        { label: "搜索", type: "primary", handle: e => { this.pagination.offset = 1; this.getData(); } },
      ],
      tableHandles: [
        { label: '批量增加总课时', type: 'primary', icon: 'el-icon-plus', handle: () => this.openLessonDialog('increase') },
        { label: '批量减少总课时', type: 'warning', icon: 'el-icon-minus', handle: () => this.openLessonDialog('decrease') },
        { label: '批量增加有效期', type: 'primary', icon: 'el-icon-plus', handle: () => this.openValidityDialog('increase') },
        { label: '批量减少有效期', type: 'warning', icon: 'el-icon-minus', handle: () => this.openValidityDialog('decrease') },
        { label: '批量变更门店', type: 'success', icon: 'el-icon-office-building', handle: () => this.openStoreDialog() },
        { label: '批量变更服务人', type: 'info', icon: 'el-icon-user', handle: () => this.openCoachDialog() },
        { label: '批量请假', type: 'danger', icon: 'el-icon-date', handle: () => this.confirmPause('start') },
        { label: '批量结束请假', type: 'primary', icon: 'el-icon-video-play', handle: () => this.confirmPause('end') }
      ],
      tableData: [],
      tableCols: [
        { label: "会员", prop: "memberName", formatter: e => (e.memberName || '') + ' ' + (e.memberMobile || '') },
        { label: "来源订单", prop: "orderNo", width: 170 },
        { label: "私教商品", prop: "productName" },
        { label: '商品类型', prop: 'productTypeName', width: 120 },
        { label: "所属门店", prop: "storeName" },
        { label: "所属服务人", prop: "coachName", width: 120, formatter: e => e.coachName || '未指定' },
        { label: "总课时", prop: "totalLessons", width: 80, formatter: row => Number(row.lessonLimitType) === 2 ? '不限' : row.totalLessons },
        { label: "已用课时", prop: "usedLessons", width: 80 },
        { label: "冻结课时", prop: "frozenLessons", width: 90, type: "html", html: e => e.frozenLessons > 0 ? '<span style="color:#E6A23C">' + e.frozenLessons + '</span>' : String(e.frozenLessons) },
        { label: "剩余课时", prop: "remainingLessons", width: 90, type: "html", html: e => Number(e.lessonLimitType) === 2 ? '不限' : e.remainingLessons > 0 ? '<span style="color:#67C23A">' + e.remainingLessons + '</span>' : String(e.remainingLessons) },
        { label: "购买时间", prop: "purchasedAt", width: 160, formatter: e => e.purchasedAt || '—' },
        { label: "生效时间（含预计）", prop: "effectiveAt", width: 160, formatter: e => e.effectiveAt || '—' },
        { label: "到期时间", prop: "expireAt", width: 160, formatter: e => e.expireAt || '长期' },
        { label: "课程状态", prop: "status", width: 90, type: "html", html: e => this.statusTag(e.status, e.activationPending) },
        {
          label: "操作",
          type: "button",
          width: 90,
          fixed: "right",
          btnList: [
            { label: "详情", type: "primary", size: "mini", handle: (row) => this.openDetail(row) },
          ]
        },
      ],
      pagination: { limit: 10, offset: 1, total: 1 },
      detailVisible: false,
      detail: null,
      lessonDialog: { show: false, operation: 'increase', lessons: 1 },
      validityDialog: { show: false, operation: 'increase', days: 1 },
      storeDialog: { show: false, storeAddrId: '' },
      coachDialog: { show: false, coachId: '' },
      coachOptions: [],
      coachOptionLoading: false,
      coachSearchSeq: 0,
    };
  },
  mounted() {
    this.getData();
    this.getStoreList();
    this.apis.ptProductType_options().then(res => {
      this.searchForm.find(item => item.prop === 'productTypeId').options = (res.list || []).map(item => ({ value: item.id, label: item.typeName }));
    });
  },
  methods: {
    canAdjustLedger() {
      const hasMultiCycle = this.selectList.some(row => {
        if (Number(row.settlementMode) !== 2) return false;
        try {
          const config = typeof row.settlementCycleConfig === 'string' ? JSON.parse(row.settlementCycleConfig || '[]') : row.settlementCycleConfig;
          return Array.isArray(config) && config.length > 0;
        } catch (e) { return true; }
      });
      if (hasMultiCycle) this.$message.warning('已选择包多月合同，不能批量增减课时或有效期，请取消勾选后重试');
      return !hasMultiCycle;
    },
    // 课程状态:1生效中 / 2已用完 / 3已过期 / 4已退款 / 5请假中
    statusTag(status, activationPending) {
      if (Number(activationPending) === 1) status = 6;
      var map = {
        6: ['待生效', '#fdf6ec', '#E6A23C', '#faecd8'],
        1: ['生效中', '#f0f9eb', '#67C23A', '#e1f3d8'],
        2: ['已用完', '#f4f4f5', '#909399', '#e9e9eb'],
        3: ['已过期', '#fdf6ec', '#E6A23C', '#faecd8'],
        4: ['已退款', '#fef0f0', '#F56C6C', '#fde2e2'],
        5: ['请假中', '#ecf5ff', '#409EFF', '#d9ecff']
      };
      var s = map[status] || ['未知', '#f4f4f5', '#909399', '#e9e9eb'];
      return '<span style="padding:2px 8px;border-radius:3px;font-size:12px;background:' + s[1] + ';color:' + s[2] + ';border:1px solid ' + s[3] + '">' + s[0] + '</span>';
    },
    async getData() {
      this.tableLoading = true;
      try {
        var res = await this.apis.memberBenefit_list({
          page: this.pagination.offset,
          limit: this.pagination.limit,
          memberKeyword: this.searchData.memberKeyword,
          productKeyword: this.searchData.productKeyword,
          productTypeId: this.searchData.productTypeId,
          storeId: this.searchData.storeId,
          status: this.searchData.status
        });
        var list = (res.page && res.page.list) || [];
        this.tableData = list;
        this.pagination.total = res.page ? res.page.totalCount : 0;
        // 统计卡:stat 与 page 同级(controller put("stat", ...))
        this.stat = res.stat || {};
      } finally {
        this.tableLoading = false;
      }
    },
    page() {
      this.getData();
    },
    async getStoreList() {
      var res = await this.apis.store_list({ page: 1, limit: 999 });
      var list = (res.page && res.page.list) || [];
      var opts = list.map(function (item) { return { value: item.storeAddrId, label: item.storeName }; });
      this.storeOptions = opts;
      this.searchForm[2].options = opts;
    },
    tableSelect(rows) {
      this.selectList = rows || [];
    },
    selectedBenefitIds() {
      if (!this.selectList.length) {
        this.$message.warning('请至少选择一条权益');
        return null;
      }
      return this.selectList.map(function (item) { return item.id; });
    },
    clearSelection() {
      if (this.$refs.benefitTable) {
        this.$refs.benefitTable.clearSelection();
      }
      this.selectList = [];
    },
    openLessonDialog(operation) {
      if (!this.selectedBenefitIds()) return;
      if (!this.canAdjustLedger()) return;
      this.lessonDialog.operation = operation;
      this.lessonDialog.lessons = 1;
      this.lessonDialog.show = true;
    },
    submitLessons() {
      if (!this.canAdjustLedger()) return;
      var benefitIds = this.selectedBenefitIds();
      var lessons = Number(this.lessonDialog.lessons);
      if (!benefitIds || !Number.isInteger(lessons) || lessons <= 0) {
        this.$message.warning('调整课时必须是大于 0 的整数');
        return;
      }
      var operation = this.lessonDialog.operation;
      var decreasing = operation === 'decrease';
      var message = decreasing
        ? '将从每条权益的剩余可约课时扣减 ' + lessons + ' 节，已用和已预约课时不变。确认继续吗？'
        : '每条权益的总课时和剩余课时都将增加 ' + lessons + ' 节。确认继续吗？';
      this.$confirm(message, decreasing ? '批量减少总课时' : '批量增加总课时', { type: 'warning' }).then(async () => {
        try {
          await this.apis.memberBenefit_batchAdjustTotalLessons({ benefitIds: benefitIds, operation: operation, lessons: lessons });
          this.$message.success('批量调整总课时成功');
          this.lessonDialog.show = false;
          this.clearSelection();
          this.getData();
        } catch (e) {
          this.$message.error((e && (e.msg || e.message)) || '批量调整总课时失败');
        }
      }).catch((e) => {
        if (e !== 'cancel' && e !== 'close') {
          this.$message.error('批量调整总课时未完成');
        }
      });
    },
    openValidityDialog(operation) {
      if (!this.selectedBenefitIds()) return;
      if (!this.canAdjustLedger()) return;
      this.validityDialog.operation = operation;
      this.validityDialog.days = 1;
      this.validityDialog.show = true;
    },
    submitValidity() {
      if (!this.canAdjustLedger()) return;
      var benefitIds = this.selectedBenefitIds();
      var days = Number(this.validityDialog.days);
      if (!benefitIds || !Number.isInteger(days) || days <= 0) {
        this.$message.warning('调整天数必须是大于 0 的整数');
        return;
      }
      var operation = this.validityDialog.operation;
      this.$confirm('将按每条权益当前到期时间逐条调整 ' + days + ' 天，确认继续吗？', '批量调整有效期', {
        type: 'warning'
      }).then(async () => {
        try {
          await this.apis.memberBenefit_batchAdjustExpireDate({ benefitIds: benefitIds, operation: operation, days: days });
          this.$message.success('批量调整成功');
          this.validityDialog.show = false;
          this.clearSelection();
          this.getData();
        } catch (e) {
          this.$message.error((e && (e.msg || e.message)) || '批量调整失败');
        }
      }).catch((e) => {
        if (e !== 'cancel' && e !== 'close') {
          this.$message.error('批量调整未完成');
        }
      });
    },
    openStoreDialog() {
      if (!this.selectedBenefitIds()) return;
      this.storeDialog.storeAddrId = '';
      this.storeDialog.show = true;
    },
    submitStore() {
      var benefitIds = this.selectedBenefitIds();
      if (!benefitIds || !this.storeDialog.storeAddrId) {
        this.$message.warning('请选择目标门店');
        return;
      }
      this.$confirm('确认同步变更所选合同及对应购买记录的门店吗？', '批量变更门店', {
        type: 'warning'
      }).then(async () => {
        try {
          await this.apis.memberBenefit_batchChangeStore({ benefitIds: benefitIds, storeAddrId: this.storeDialog.storeAddrId });
          this.$message.success('批量变更成功');
          this.storeDialog.show = false;
          this.clearSelection();
          this.getData();
        } catch (e) {
          this.$message.error((e && (e.msg || e.message)) || '批量变更门店失败');
        }
      }).catch((e) => {
        if (e !== 'cancel' && e !== 'close') {
          this.$message.error('批量变更门店未完成');
        }
      });
    },
    openCoachDialog() {
      if (!this.selectedBenefitIds()) return;
      this.coachDialog.coachId = '';
      this.coachOptions = [];
      this.coachSearchSeq++;
      this.coachOptionLoading = false;
      this.coachDialog.show = true;
    },
    coachOptionLabel(item) {
      var mobile = item.mobile ? ' ' + item.mobile : '';
      var stores = item.storeNames ? ' · ' + item.storeNames : '';
      return (item.coachName || '未命名教练') + mobile + '（ID:' + item.id + '）' + stores;
    },
    async searchCoachOptions(keyword) {
      var value = (keyword || '').trim();
      var seq = ++this.coachSearchSeq;
      if (!value) {
        this.coachOptions = [];
        this.coachOptionLoading = false;
        return;
      }
      this.coachOptionLoading = true;
      try {
        var res = await this.apis.memberBenefit_coachOptions({ keyword: value });
        if (seq === this.coachSearchSeq) {
          this.coachOptions = (res && res.list) || [];
        }
      } catch (e) {
        if (seq === this.coachSearchSeq) {
          this.coachOptions = [];
        }
      } finally {
        if (seq === this.coachSearchSeq) {
          this.coachOptionLoading = false;
        }
      }
    },
    submitCoach() {
      var benefitIds = this.selectedBenefitIds();
      if (!benefitIds) return;
      var coachId = this.coachDialog.coachId || '';
      var message = coachId ? '确认将选中权益的所属服务人变更为所选教练吗？' : '确认清空选中权益的所属服务人吗？';
      this.$confirm(message, '批量变更服务人', { type: 'warning' }).then(async () => {
        try {
          await this.apis.memberBenefit_batchChangeCoach({ benefitIds: benefitIds, coachId: coachId });
          this.$message.success('批量变更服务人成功');
          this.coachDialog.show = false;
          this.clearSelection();
          this.getData();
        } catch (e) {
          this.$message.error((e && (e.msg || e.message)) || '批量变更服务人失败');
        }
      }).catch((e) => {
        if (e !== 'cancel' && e !== 'close') {
          this.$message.error('批量变更服务人未完成');
        }
      });
    },
    confirmPause(action) {
      var benefitIds = this.selectedBenefitIds();
      if (!benefitIds) return;
      var starting = action === 'start';
      var title = starting ? '批量请假' : '批量结束请假';
      var message = starting
        ? '请假后会员将不能预约。存在未完成预约的权益不能请假，请先处理预约。确认继续吗？'
        : '结束后将按每条权益的实际请假时长自动顺延到期时间，确认继续吗？';
      this.$confirm(message, title, { type: 'warning' }).then(async () => {
        try {
          if (starting) {
            await this.apis.memberBenefit_batchStartPause({ benefitIds: benefitIds });
          } else {
            await this.apis.memberBenefit_batchEndPause({ benefitIds: benefitIds });
          }
          this.$message.success(starting ? '批量请假成功' : '批量结束请假成功');
          this.clearSelection();
          this.getData();
        } catch (e) {
          this.$message.error((e && (e.msg || e.message)) || (starting ? '批量请假失败' : '批量结束请假失败'));
        }
      }).catch((e) => {
        if (e !== 'cancel' && e !== 'close') {
          this.$message.error(title + '未完成');
        }
      });
    },
    async openDetail(row) {
      this.detail = null;
      this.detailVisible = true;
      var res = await this.apis.memberBenefit_info({ id: row.id });
      this.detail = (res && res.entity) || null;
    },
  },
};
</script>

<style scoped lang="scss">
.page-head { margin-bottom: 12px; }
.page-title { margin: 0; font-size: 20px; }
.page-sub { margin: 4px 0 0; color: #909399; font-size: 13px; }
.stat-row { margin-bottom: 16px; }
.stat-card { text-align: center; }
.stat-num { font-size: 26px; font-weight: bold; line-height: 1.2; }
.stat-label { color: #909399; font-size: 13px; margin-top: 6px; }
.unit-text { margin-left: 8px; color: #606266; }
.dialog-tip { color: #909399; font-size: 13px; line-height: 22px; padding-left: 100px; }
.detail-wrap { padding: 0 20px 20px; }
.detail-section-title { font-weight: bold; color: #303133; margin: 18px 0 10px; padding-left: 8px; border-left: 3px solid #409EFF; }
.detail-row { line-height: 32px; color: #606266; }
.detail-row .lab { display: inline-block; color: #909399; margin-right: 8px; min-width: 66px; }
.lesson-row { text-align: center; background: #f5f7fa; border-radius: 4px; padding: 12px 0; }
.lesson-num { font-size: 22px; font-weight: bold; }
.lesson-lab { color: #909399; font-size: 12px; margin-top: 4px; }
</style>
