<template>
  <div>
    <div class="page-head">
      <h2 class="page-title">私教合同</h2>
      <p class="page-sub">新合同支付成功后第7天生效；期间首次完成上课则提前生效。有效期按日期计算，生效日当天开始有效，到期日当天仍有效。待生效时可预约，生效后可请假。</p>
      <p class="page-sub">包多月按购买时的多周期配置结算，课时不支持批量调整；手动增减有效期只影响最后一期，请假延长所在期并顺延后续未结算周期。</p>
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

    <el-dialog title="批量请假" :visible.sync="pauseDialog.show" width="620px"
      :close-on-click-modal="false" :close-on-press-escape="!pauseDialog.loading"
      :show-close="!pauseDialog.loading">
      <el-form label-width="100px">
        <el-form-item label="请假日期" required>
          <el-date-picker v-model="pauseDialog.range" type="daterange"
            value-format="yyyy-MM-dd" format="yyyy-MM-dd"
            start-placeholder="开始日期" end-placeholder="结束日期" range-separator="至"
            :disabled="pauseDialog.loading" style="width: 460px" />
        </el-form-item>
        <div v-if="pauseDays(pauseDialog.range)" class="dialog-tip">共 {{ pauseDays(pauseDialog.range) }} 天（包含开始日和结束日）</div>
        <div class="dialog-tip">按自然日请假，包含开始和结束日期。例如29日至31日为3天，次月1日恢复。请假期间不能预约，结束后按请假天数顺延有效期。</div>
      </el-form>
      <span slot="footer">
        <el-button :disabled="pauseDialog.loading" @click="pauseDialog.show = false">取消</el-button>
        <el-button type="primary" :loading="pauseDialog.loading" @click="submitPause">确定</el-button>
      </span>
    </el-dialog>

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
        <div class="dialog-tip">将按每条选中权益当前的到期日期逐条增加或减少，不会统一改成同一个日期。</div>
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
      :title="coachDialog.operation === 'add' ? '批量增加服务人员' : coachDialog.operation === 'sales' ? '批量变更销售人' : '批量变更默认服务人'"
      :visible.sync="coachDialog.show"
      width="520px"
      :close-on-click-modal="false">
      <el-form label-width="100px">
        <el-form-item :label="coachDialog.operation === 'add' ? '新增人员' : coachDialog.operation === 'sales' ? '销售人' : '默认服务人'">
          <el-select
            v-model="coachDialog.coachId"
            filterable
            remote
            clearable
            reserve-keyword
            :remote-method="searchCoachOptions"
            :loading="coachOptionLoading"
            :placeholder="coachDialog.operation === 'add' ? '输入姓名、手机号或ID搜索' : '输入姓名、手机号或ID搜索；清空表示取消指定'"
            style="width: 350px">
            <el-option
              v-for="item in coachOptions"
              :key="item.id"
              :label="coachOptionLabel(item)"
              :value="item.id" />
          </el-select>
        </el-form-item>
        <div class="dialog-tip" v-if="coachDialog.operation === 'sales'">变更来源订单销售人；已发提成和已有预约保持原归属，后续到账提成归新销售人。未人工调整的默认服务人随销售人变更。</div>
        <div class="dialog-tip" v-else>服务人员可跨门店分配，均可查看会员并主动代约；增加人员不会改变订单销售归属和已有预约的授课教练。</div>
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
          <el-col :span="12"><span class="lab">课程状态</span><span v-html="statusTag(detail.status, detail.activationPending, detail.expireAt)"></span></el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">会员</span>{{ detail.memberName || '—' }}</el-col>
          <el-col :span="12"><span class="lab">手机号</span>{{ detail.memberMobile || '—' }}</el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">私教商品</span>{{ detail.productName || '—' }}</el-col>
          <el-col :span="12"><span class="lab">所属门店</span>{{ detail.storeName || '—' }}</el-col>
          <el-col :span="12"><span class="lab">销售人</span>{{ detail.salesCoachName || '系统' }}</el-col>
          <el-col :span="12"><span class="lab">默认服务人</span>{{ detail.coachName || '未指定' }}</el-col>
        </el-row>
        <div class="detail-section-title">服务人员</div>
        <div v-if="detail.serviceCoaches && detail.serviceCoaches.length" class="service-coaches">
          <el-tag v-for="coach in detail.serviceCoaches" :key="coach.id" size="small"
                  :closable="Number(detail.status) !== 4"
                  @close="removeDetailServiceCoach(coach)">
            {{ coach.coachName || 'ID:' + coach.id }}{{ Number(coach.defaultCoach) === 1 ? '（默认）' : '' }}{{ Number(coach.status) !== 1 ? '（已停用）' : '' }}
          </el-tag>
        </div>
        <div v-else class="detail-empty">暂无服务人员</div>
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
          <el-col :span="12"><span class="lab">{{ Number(detail.activationPending) === 1 ? '预计生效' : '生效日期' }}</span>{{ contractDate(detail.effectiveAt) || '—' }}</el-col>
          <el-col :span="12"><span class="lab">到期日期</span>{{ contractDate(detail.expireAt) || '长期有效' }}</el-col>
        </el-row>
        <el-row class="detail-row" v-if="detail.pauseStartedAt">
          <el-col :span="24"><span class="lab">请假开始</span>{{ detail.pauseStartedAt || '—' }}
          </el-col>
          <el-col :span="24"><span class="lab">请假结束</span>{{ detail.pauseEndsAt || '未设置，需手动结束' }}</el-col>
        </el-row>
        <div class="detail-section-title">修改记录</div>
        <el-table :data="changeLogs" size="mini" border empty-text="暂无修改记录">
          <el-table-column prop="createdAt" label="时间" width="150" />
          <el-table-column prop="actionName" label="操作" width="105" />
          <el-table-column prop="operatorId" label="操作人ID" width="90" />
          <el-table-column label="变更内容" min-width="170">
            <template slot-scope="scope">{{ changeSummary(scope.row) }}</template>
          </el-table-column>
        </el-table>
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
        orderNo: '',
        productTypeId: '',
        storeId: '',
        status: ''
      },
      searchForm: [
        { type: "input", placeholder: "会员姓名/手机号", prop: "memberKeyword", width: 200 },
        { type: "input", placeholder: "粘贴来源订单号", prop: "orderNo", width: 200 },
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
        { label: '批量变更销售人', type: 'info', icon: 'el-icon-user', handle: () => this.openCoachDialog('sales') },
        { label: '批量变更默认服务人', type: 'info', icon: 'el-icon-user', handle: () => this.openCoachDialog('replace') },
        { label: '批量增加服务人员', type: 'primary', icon: 'el-icon-plus', handle: () => this.openCoachDialog('add') },
        { label: '批量请假', type: 'danger', icon: 'el-icon-date', handle: () => this.openPauseDialog() },
        { label: '批量结束请假', type: 'primary', icon: 'el-icon-video-play', handle: () => this.confirmEndPause() }
      ],
      tableData: [],
      tableCols: [
        { label: "会员", prop: "memberName", formatter: e => (e.memberName || '') + ' ' + (e.memberMobile || '') },
        { label: "来源订单", prop: "orderNo", width: 170 },
        { label: "私教商品", prop: "productName" },
        { label: '商品类型', prop: 'productTypeName', width: 120 },
        { label: "所属门店", prop: "storeName" },
        { label: "销售人", prop: "salesCoachName", width: 105, formatter: e => e.salesCoachName || '系统' },
        { label: "服务人员", prop: "serviceCoachNames", width: 190, formatter: e => e.serviceCoachNames || '未指定' },
        { label: "总课时", prop: "totalLessons", width: 80, formatter: row => Number(row.lessonLimitType) === 2 ? '不限' : row.totalLessons },
        { label: "已用课时", prop: "usedLessons", width: 80 },
        { label: "冻结课时", prop: "frozenLessons", width: 90, type: "html", html: e => e.frozenLessons > 0 ? '<span style="color:#E6A23C">' + e.frozenLessons + '</span>' : String(e.frozenLessons) },
        { label: "剩余课时", prop: "remainingLessons", width: 90, type: "html", html: e => Number(e.lessonLimitType) === 2 ? '不限' : e.remainingLessons > 0 ? '<span style="color:#67C23A">' + e.remainingLessons + '</span>' : String(e.remainingLessons) },
        { label: "购买时间", prop: "purchasedAt", width: 160, formatter: e => e.purchasedAt || '—' },
        { label: "生效日期（含预计）", prop: "effectiveAt", width: 145, formatter: e => this.contractDate(e.effectiveAt) || '—' },
        { label: "到期日期", prop: "expireAt", width: 120, formatter: e => this.contractDate(e.expireAt) || '长期' },
        { label: "请假日期", prop: "pauseStartedAt", width: 230, formatter: e => e.pauseStartedAt
          ? e.pauseStartedAt + ' 至 ' + (e.pauseEndsAt || '手动结束') : '—' },
        { label: "课程状态", prop: "status", width: 90, type: "html", html: e => this.statusTag(e.status, e.activationPending, e.expireAt) },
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
      changeLogs: [],
      pauseDialog: { show: false, range: [], benefitIds: [], loading: false },
      pauseEndLoading: false,
      lessonDialog: { show: false, operation: 'increase', lessons: 1 },
      validityDialog: { show: false, operation: 'increase', days: 1 },
      storeDialog: { show: false, storeAddrId: '' },
      coachDialog: { show: false, coachId: '', operation: 'replace' },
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
    contractDate(value) {
      return value ? String(value).slice(0, 10) : '';
    },
    canAdjustLessons() {
      const hasMultiCycle = this.selectList.some(row => {
        if (Number(row.settlementMode) !== 2) return false;
        try {
          const config = typeof row.settlementCycleConfig === 'string' ? JSON.parse(row.settlementCycleConfig || '[]') : row.settlementCycleConfig;
          return Array.isArray(config) && config.length > 0;
        } catch (e) { return true; }
      });
      if (hasMultiCycle) this.$message.warning('已选择包多月合同，不能批量增减课时，请取消勾选后重试');
      return !hasMultiCycle;
    },
    isBenefitExpired(expireAt) {
      if (!expireAt) return false;
      var m = /^(\d{4})[-/](\d{1,2})[-/](\d{1,2})/.exec(String(expireAt).trim());
      if (m) {
        var nextDayStart = new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3]) + 1).getTime();
        return !isNaN(nextDayStart) && nextDayStart <= Date.now();
      }
      var d = new Date(expireAt);
      if (isNaN(d.getTime())) return false;
      return new Date(d.getFullYear(), d.getMonth(), d.getDate() + 1).getTime() <= Date.now();
    },
    // 课程状态:1生效中 / 2已用完 / 3已过期 / 4已退款 / 5请假中
    statusTag(status, activationPending, expireAt) {
      if (Number(status) === 1 && this.isBenefitExpired(expireAt)) status = 3;
      else if (Number(activationPending) === 1) status = 6;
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
          orderNo: String(this.searchData.orderNo || '').trim(),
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
      if (!this.canAdjustLessons()) return;
      this.lessonDialog.operation = operation;
      this.lessonDialog.lessons = 1;
      this.lessonDialog.show = true;
    },
    submitLessons() {
      if (!this.canAdjustLessons()) return;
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
      this.validityDialog.operation = operation;
      this.validityDialog.days = 1;
      this.validityDialog.show = true;
    },
    submitValidity() {
      var benefitIds = this.selectedBenefitIds();
      var days = Number(this.validityDialog.days);
      if (!benefitIds || !Number.isInteger(days) || days <= 0) {
        this.$message.warning('调整天数必须是大于 0 的整数');
        return;
      }
      var operation = this.validityDialog.operation;
      this.$confirm('将按每条权益当前到期日期逐条调整 ' + days + ' 天，确认继续吗？', '批量调整有效期', {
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
    openCoachDialog(operation) {
      if (!this.selectedBenefitIds()) return;
      this.coachDialog.operation = operation;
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
      var adding = this.coachDialog.operation === 'add';
      var sales = this.coachDialog.operation === 'sales';
      if (adding && !coachId) {
        this.$message.warning('请选择要增加的服务人员');
        return;
      }
      var title = adding ? '批量增加服务人员' : sales ? '批量变更销售人' : '批量变更默认服务人';
      var message = sales ? (coachId ? '确认变更所选合同的销售人吗？已发提成保持原归属。' : '确认清空所选合同的销售人吗？') :
        adding ? '确认将所选教练加入这些合同的服务人员吗？' :
        coachId ? '确认变更所选合同的默认服务人吗？' : '确认清空所选合同的默认服务人吗？';
      this.$confirm(message, title, { type: 'warning' }).then(async () => {
        try {
          if (adding) {
            await this.apis.memberBenefit_batchUpdateServiceCoaches({ benefitIds, coachId, operation: 'add' });
          } else if (sales) {
            await this.apis.memberBenefit_batchChangeSalesCoach({ benefitIds, coachId });
          } else {
            await this.apis.memberBenefit_batchChangeCoach({ benefitIds, coachId });
          }
          this.$message.success(title + '成功');
          this.coachDialog.show = false;
          this.clearSelection();
          this.getData();
        } catch (e) {
          this.$message.error((e && (e.msg || e.message)) || (title + '失败'));
        }
      }).catch((e) => {
        if (e !== 'cancel' && e !== 'close') {
          this.$message.error(title + '未完成');
        }
      });
    },
    removeDetailServiceCoach(coach) {
      if (!this.detail || !coach || !coach.id) return;
      var benefitId = this.detail.id;
      this.$confirm('确认移除该合同的服务人员“' + (coach.coachName || coach.id) + '”吗？', '移除服务人员', {
        type: 'warning'
      }).then(async () => {
        try {
          await this.apis.memberBenefit_batchUpdateServiceCoaches({
            benefitIds: [benefitId], coachId: coach.id, operation: 'remove'
          });
          this.$message.success('服务人员已移除');
          await this.openDetail({ id: benefitId });
          this.getData();
        } catch (e) {
          this.$message.error((e && (e.msg || e.message)) || '移除服务人员失败');
        }
      }).catch((e) => {
        if (e !== 'cancel' && e !== 'close') this.$message.error('移除服务人员未完成');
      });
    },
    pauseDays(range) {
      if (!range || range.length !== 2) return 0;
      var start = Date.parse(range[0] + 'T00:00:00+08:00');
      var end = Date.parse(range[1] + 'T00:00:00+08:00');
      return Number.isFinite(start) && Number.isFinite(end) && end >= start
        ? Math.round((end - start) / 86400000) + 1 : 0;
    },
    openPauseDialog() {
      var benefitIds = this.selectedBenefitIds();
      if (!benefitIds || this.pauseDialog.loading) return;
      this.pauseDialog = { show: true, range: [], benefitIds: benefitIds.slice(), loading: false };
    },
    async submitPause() {
      if (this.pauseDialog.loading) return;
      var range = this.pauseDialog.range;
      if (!range || range.length !== 2) {
        this.$message.warning('请选择请假开始和结束日期');
        return;
      }
      // 按北京时间的日期校验，今天即使已过零点仍可开始请假，同日范围计为一天。
      var days = this.pauseDays(range);
      var today = new Date(Date.now() + 8 * 60 * 60 * 1000).toISOString().slice(0, 10);
      if (!days || range[0] < today) {
        this.$message.warning('开始日期不能早于今天，结束日期不能早于开始日期');
        return;
      }
      this.pauseDialog.loading = true;
      try {
        await this.$confirm('本次请假共 ' + days + ' 天（包含开始日和结束日）。请假期间会员不能预约，存在未完成预约的权益请先处理预约。确认设置吗？', '批量请假', { type: 'warning' });
        await this.apis.memberBenefit_batchStartPause({
          benefitIds: this.pauseDialog.benefitIds,
          pauseStartsAt: range[0], pauseEndsAt: range[1]
        });
        this.$message.success('请假日期已设置，共 ' + days + ' 天，结束日期过后自动恢复');
        this.pauseDialog.show = false;
        this.clearSelection();
        this.getData();
      } catch (e) {
        if (e !== 'cancel' && e !== 'close') {
          this.$message.error((e && (e.msg || e.message)) || '批量请假失败');
        }
      } finally {
        this.pauseDialog.loading = false;
      }
    },
    async confirmEndPause() {
      if (this.pauseEndLoading) return;
      var benefitIds = this.selectedBenefitIds();
      if (!benefitIds) return;
      this.pauseEndLoading = true;
      try {
        await this.$confirm('未开始的请假将取消；已开始的请假按实际时长顺延，最长截止到设定的结束时间。确认继续吗？', '批量结束请假', { type: 'warning' });
        await this.apis.memberBenefit_batchEndPause({ benefitIds: benefitIds });
        this.$message.success('批量结束请假成功');
        this.clearSelection();
        this.getData();
      } catch (e) {
        if (e !== 'cancel' && e !== 'close') {
          this.$message.error((e && (e.msg || e.message)) || '批量结束请假失败');
        }
      } finally {
        this.pauseEndLoading = false;
      }
    },
    async openDetail(row) {
      this.detail = null;
      this.changeLogs = [];
      this.detailVisible = true;
      const [res, logs] = await Promise.all([
        this.apis.memberBenefit_info({ id: row.id }),
        this.apis.memberBenefit_changeLogs({ id: row.id })
      ]);
      if (!this.detailVisible) return;
      this.detail = (res && res.entity) || null;
      this.changeLogs = (logs && logs.list) || [];
    },
    changeSummary(row) {
      try {
        const oldValue = JSON.parse(row.oldValue || '{}');
        const newValue = JSON.parse(row.newValue || '{}');
        return Object.keys(newValue).filter(key => String(oldValue[key]) !== String(newValue[key]))
          .map(key => key + ': ' + (oldValue[key] == null ? '空' : oldValue[key]) + ' → ' + (newValue[key] == null ? '空' : newValue[key])).join('；') || '无字段变化';
      } catch (e) {
        return '记录格式异常';
      }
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
.service-coaches .el-tag { margin: 0 8px 8px 0; }
.lesson-row { text-align: center; background: #f5f7fa; border-radius: 4px; padding: 12px 0; }
.lesson-num { font-size: 22px; font-weight: bold; }
.lesson-lab { color: #909399; font-size: 12px; margin-top: 4px; }
</style>
