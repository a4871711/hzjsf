<template>
  <div>
    <div class="page-head">
      <h2 class="page-title">预约记录</h2>
      <p class="page-sub">教练确认后，会员到店扫描动态上课码签课；未扫码由管理员人工签课，不再到时间自动完课。</p>
    </div>

    <!-- 顶部统计卡:取 list 返回的 stat -->
    <el-row :gutter="12" class="stat-row">
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-num" style="color:#409EFF">{{ stat.bookedCount || 0 }}</div>
          <div class="stat-label">待上课</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-num" style="color:#67C23A">{{ stat.finishedCount || 0 }}</div>
          <div class="stat-label">已签课</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-num" style="color:#909399">{{ stat.cancelledCount || 0 }}</div>
          <div class="stat-label">已取消</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-num" style="color:#F56C6C">{{ stat.noShowCount || 0 }}</div>
          <div class="stat-label">爽约</div>
        </el-card>
      </el-col>
    </el-row>

    <r-search ref="search" :searchData="searchData" :searchForm="searchForm" :searchHandle="searchHandle" />
    <r-table
      :isSelection="false"
      :isHandle="true"
      :isPagination="true"
      :tableData="tableData"
      :tableCols="tableCols"
      :tablePage="pagination"
      :loading="tableLoading"
      :tableHandles="tableHandles"
      @refresh="page()" />

    <el-dialog title="无会籍卡预约开门规则" :visible.sync="doorRuleVisible" width="520px" :close-on-click-modal="false" @close="doorRuleSeq++">
      <div v-loading="doorRuleLoading">
        <p>此设置对所有门店生效。有有效会籍卡的会员继续按会籍卡规则开门。</p>
        <p>开启后，无会籍卡的会员需先约课并由教练确认；从上课前30分钟起，可在2小时内使用开门码。</p>
        <p style="color:#909399">例如14:00上课，开门时段为13:30至15:30。</p>
        <el-alert v-if="doorRuleError" :title="doorRuleError" type="error" :closable="false" />
        <el-radio-group v-if="doorRuleLoaded" v-model="doorRuleEnabled" :disabled="!checkBtn('sys:about:update') || doorRuleSaving">
          <el-radio :label="0">关闭</el-radio>
          <el-radio :label="1">开启</el-radio>
        </el-radio-group>
      </div>
      <span slot="footer">
        <el-button @click="doorRuleVisible = false" :disabled="doorRuleSaving">取消</el-button>
        <el-button v-if="checkBtn('sys:about:update')" type="primary" :loading="doorRuleSaving" :disabled="!doorRuleLoaded || doorRuleLoading" @click="saveDoorRule">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog title="门店动态上课码" :visible.sync="signVisible" width="420px" @close="stopSignCode">
      <el-select v-model="signStoreId" placeholder="选择上课门店" @change="refreshSignCode" style="width:100%">
        <el-option v-for="item in searchForm[2].options" :key="item.value" :value="item.value" :label="item.label" />
      </el-select>
      <div style="text-align:center;min-height:300px" v-loading="signLoading">
        <vue-qr v-if="signCode" :text="signCode" :size="280" :margin="10" />
        <p v-else>{{ signError || '请选择上课门店' }}</p>
        <p>请会员在“我的”中点击“扫码签课”。</p>
        <p style="color:#909399">二维码有效期3秒，页面会自动刷新，请使用当前显示的二维码。</p>
        <el-button @click="refreshSignCode" :disabled="signLoading">刷新上课码</el-button>
      </div>
    </el-dialog>
    <!-- 预约详情抽屉 -->
    <el-drawer title="预约详情" :visible.sync="detailVisible" size="560px" :append-to-body="true">
      <div class="detail-wrap" v-if="detail">
        <div class="detail-section-title">预约信息</div>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">预约编号</span>{{ detail.appointmentNo || '—' }}</el-col>
          <el-col :span="12"><span class="lab">预约状态</span><span v-html="statusTag(detail.appointmentStatus)"></span></el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="24"><span class="lab">订单编号</span>{{ detail.orderNo || '—' }}</el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">会员</span>{{ detail.memberName || '—' }}</el-col>
          <el-col :span="12"><span class="lab">手机号</span>{{ detail.memberMobile || '—' }}</el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">私教商品</span>{{ detail.productName || '—' }}</el-col>
          <el-col :span="12"><span class="lab">关联权益</span>{{ detail.benefitNo || '—' }}</el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">教练</span>{{ detail.coachName || '—' }}</el-col>
          <el-col :span="12"><span class="lab">上课门店</span>{{ detail.storeName || '—' }}</el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">预约日期</span>{{ detail.appointmentDate || '—' }}</el-col>
          <el-col :span="12"><span class="lab">上课时间</span>{{ detail.startTime }}–{{ detail.endTime }}</el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">消耗课时</span>{{ detail.consumedLessonCount }}</el-col>
          <el-col :span="12"><span class="lab">预约来源</span>{{ sourceText(detail.sourceType) }}</el-col>
        </el-row>

        <div class="detail-section-title">训练计划</div>
        <div v-if="detail.trainingPlan && detail.trainingPlan.version" class="training-plan">
          <el-tag type="success" size="small">已备课</el-tag>
          <div class="plan-heading">课前情况</div>
          <div v-for="field in trainingPreFields" :key="field.key" class="plan-field">
            <span>{{ field.label }}</span><span>{{ detail.trainingPlan.content[field.key] || '未填写' }}</span>
          </div>
          <div class="plan-heading">训练动作</div>
          <el-table :data="detail.trainingPlan.content.actions" border size="mini" empty-text="未填写">
            <el-table-column prop="part" label="训练部位"><template slot-scope="scope"><span class="plan-text">{{ scope.row.part }}</span></template></el-table-column>
            <el-table-column prop="sets" label="组数"><template slot-scope="scope"><span class="plan-text">{{ scope.row.sets }}</span></template></el-table-column>
            <el-table-column prop="comment" label="训练评语"><template slot-scope="scope"><span class="plan-text">{{ scope.row.comment }}</span></template></el-table-column>
          </el-table>
          <div class="plan-field"><span>训练结果</span><span>{{ detail.trainingPlan.content.result || '未填写' }}</span></div>
          <div class="plan-field"><span>运动强度</span><span>{{ detail.trainingPlan.content.intensity || '未填写' }}</span></div>
          <div class="plan-heading">有氧运动</div>
          <div v-if="!detail.trainingPlan.content.cardio.length">未填写</div>
          <div v-for="(item, index) in detail.trainingPlan.content.cardio" :key="index" class="plan-cardio">
            <div v-for="field in trainingCardioFields" :key="field.key" class="plan-field"><span>{{ field.label }}</span><span>{{ item[field.key] || '未填写' }}</span></div>
          </div>
          <div class="plan-heading">下次课程目标计划</div>
          <div class="plan-text">{{ detail.trainingPlan.content.nextPlan || '未填写' }}</div>
          <div class="plan-field"><span>时间</span><span>{{ detail.trainingPlan.content.nextTime || '未填写' }}</span></div>
          <div class="plan-updated">最近保存：{{ detail.trainingPlan.updatedAt }}</div>
        </div>
        <div v-else>未备课</div>

        <div class="detail-section-title">状态时间</div>
        <el-row class="detail-row">
          <el-col :span="24"><span class="lab">取消原因</span>{{ detail.cancelReason || '—' }}</el-col>
        </el-row>
        <el-row class="detail-row"><el-col :span="24"><span class="lab">取消人</span>{{ detail.cancelActorName || '—' }}</el-col></el-row>
        <el-row class="detail-row">
          <el-col :span="24"><span class="lab">备注</span><span class="remark-content">{{ detail.remark || '—' }}</span></el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">取消时间</span>{{ detail.cancelAt || '—' }}</el-col>
          <el-col :span="12"><span class="lab">扫码签课时间</span>{{ detail.finishAt || '—' }}</el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="24"><span class="lab">预约时间</span>{{ detail.createdAt || '—' }}</el-col>
        </el-row>
      </div>
    </el-drawer>

    <!-- 取消弹窗:填原因 -->
    <el-dialog title="取消预约" :visible.sync="cancelVisible" width="480px" :append-to-body="true">
      <el-form label-width="90px" size="medium">
        <el-form-item label="取消原因">
          <el-input v-model="cancelReason" type="textarea" :rows="3" placeholder="请填写取消原因（选填）" style="width:320px"></el-input>
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button @click="cancelVisible = false">取消</el-button>
        <el-button type="primary" :loading="cancelLoading" @click="submitCancel">确认取消预约</el-button>
      </div>
    </el-dialog>

    <el-dialog title="预约改签" :visible.sync="rescheduleVisible" width="480px" :append-to-body="true"
      :close-on-click-modal="false" :close-on-press-escape="!rescheduleLoading" :show-close="!rescheduleLoading">
      <el-form label-width="90px" size="medium">
        <el-form-item label="原预约" v-if="rescheduleRow">
          {{ rescheduleRow.appointmentDate }} {{ rescheduleRow.startTime }}–{{ rescheduleRow.endTime }}
        </el-form-item>
        <el-form-item label="新日期" required>
          <el-date-picker v-model="rescheduleForm.date" type="date" value-format="yyyy-MM-dd"
            :disabled="rescheduleLoading" placeholder="选择日期" style="width:260px" />
        </el-form-item>
        <el-form-item label="开始时间" required>
          <el-time-picker v-model="rescheduleForm.startTime" format="HH:mm" value-format="HH:mm"
            :disabled="rescheduleLoading" placeholder="开始时间" style="width:160px" />
        </el-form-item>
        <el-alert title="课程时长、授课教练和确认状态保持不变，保存时会检查排班、时间冲突与预约次数限制。"
          type="info" :closable="false" show-icon />
        <el-alert v-if="rescheduleError" :title="rescheduleError" type="error" :closable="false" style="margin-top:12px" />
      </el-form>
      <div slot="footer">
        <el-button @click="rescheduleVisible = false" :disabled="rescheduleLoading">取消</el-button>
        <el-button type="primary" :loading="rescheduleLoading" @click="submitReschedule">保存改签</el-button>
      </div>
    </el-dialog>

    <!-- 后台备注弹窗:与取消原因分开保存,不影响预约状态。 -->
    <el-dialog title="预约备注" :visible.sync="remarkVisible" width="520px" :append-to-body="true">
      <el-form label-width="80px" size="medium">
        <el-form-item label="备注">
          <el-input
            v-model="remarkText"
            type="textarea"
            :rows="5"
            maxlength="500"
            show-word-limit
            placeholder="请输入预约备注，清空后保存可删除原备注">
          </el-input>
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button @click="remarkVisible = false">取消</el-button>
        <el-button type="primary" :loading="remarkLoading" @click="submitRemark">保存备注</el-button>
      </div>
    </el-dialog>

    <!-- 教练代约课抽屉 -->
    <el-drawer title="教练代约课" :visible.sync="bookVisible" size="480px" :append-to-body="true">
      <div class="book-wrap">
        <el-alert type="info" :closable="false" show-icon
          title="教练和会员可按姓名、手机号或 ID 搜索；后台代约支持预约已过去的任意时间段（教练端不可预约过去时间）。"
          style="margin-bottom:16px" />
        <el-form :model="bookForm" label-width="100px" size="medium">
          <el-form-item label="教练" required>
            <el-select
              v-model="bookForm.coachId"
              filterable
              remote
              clearable
              reserve-keyword
              :remote-method="searchCoachOptions"
              :loading="coachOptionLoading"
              @change="onCoachChange"
              placeholder="输入姓名、手机号或ID搜索"
              style="width:320px">
              <el-option
                v-for="item in coachOptions"
                :key="item.id"
                :label="coachOptionLabel(item)"
                :value="item.id">
              </el-option>
            </el-select>
          </el-form-item>
          <el-form-item label="会员" required>
            <el-select
              v-model="bookForm.memberId"
              filterable
              remote
              clearable
              reserve-keyword
              :remote-method="searchMemberOptions"
              :loading="memberOptionLoading"
              @change="onMemberChange"
              placeholder="输入姓名、手机号或ID搜索"
              style="width:320px">
              <el-option
                v-for="item in memberOptions"
                :key="item.id"
                :label="memberOptionLabel(item)"
                :value="item.id">
              </el-option>
            </el-select>
          </el-form-item>
          <el-form-item label="私教商品" required>
            <el-select
              v-model="bookForm.productId"
              @change="loadBookingStores"
              filterable
              clearable
              :loading="productOptionLoading"
              :disabled="!bookForm.coachId"
              placeholder="选择教练后自动加载"
              style="width:320px">
              <el-option
                v-for="item in productOptions"
                :key="item.id"
                :label="productOptionLabel(item)"
                :value="item.id">
              </el-option>
            </el-select>
          </el-form-item>
          <el-form-item label="上课门店" required>
            <el-select v-model="bookForm.storeId" :loading="bookingStoreLoading"
              :disabled="!bookForm.productId" placeholder="请选择上课门店" style="width:320px">
              <el-option v-for="item in bookingStoreOptions" :key="item.storeId"
                :label="item.storeName" :value="item.storeId" />
            </el-select>
          </el-form-item>
          <el-form-item label="预约日期" required>
            <el-date-picker v-model="bookForm.appointmentDate" type="date" value-format="yyyy-MM-dd"
              :picker-options="bookDateOptions" placeholder="选择日期" style="width:260px"></el-date-picker>
          </el-form-item>
          <el-form-item label="开始时间" required>
            <el-time-picker
              v-model="bookForm.startTime"
              format="HH:mm"
              value-format="HH:mm"
              @change="onBookStartTimeChange"
              placeholder="开始时间"
              style="width:160px">
            </el-time-picker>
          </el-form-item>
          <el-form-item label="结束时间" required>
            <el-time-picker
              v-model="bookForm.endTime"
              format="HH:mm"
              value-format="HH:mm"
              placeholder="结束时间"
              style="width:160px">
            </el-time-picker>
          </el-form-item>
        </el-form>
        <div class="book-footer">
          <el-button @click="bookVisible = false">取消</el-button>
          <el-button type="primary" :loading="bookLoading" @click="submitBook">提交代约</el-button>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script>
import VueQr from "vue-qr";
export default {
  components: { VueQr },
  data() {
    return {
      signVisible: false, signStoreId: null, signCode: "", signError: "", signLoading: false, signTimer: null, signSeq: 0,
      doorRuleVisible: false, doorRuleLoading: false, doorRuleSaving: false, doorRuleLoaded: false,
      doorRuleEnabled: 0, doorRuleError: '', doorRuleSeq: 0,
      rescheduleVisible: false, rescheduleLoading: false, rescheduleRow: null, rescheduleError: '', rescheduleSeq: 0,
      rescheduleForm: { date: '', startTime: '' },
      tableLoading: false,
      stat: {},
      searchData: {
        memberKeyword: '',
        coachName: '',
        storeId: '',
        appointmentStatus: '',
        sourceType: '',
        dateRange: []
      },
      searchForm: [
        { type: "input", placeholder: "会员姓名/手机号", prop: "memberKeyword", width: 200 },
        { type: "input", placeholder: "教练姓名", prop: "coachName", width: 160 },
        { type: "select", placeholder: "上课门店", prop: "storeId", width: 180, options: [] },
        { type: "select", placeholder: "预约状态", prop: "appointmentStatus", width: 160, options: [
          { value: 5, label: '待教练确认' },
          { value: 1, label: '已预约' },
          { value: 3, label: '已签课' },
          { value: 2, label: '已取消' },
          { value: 4, label: '爽约' }
        ] },
        { type: "select", placeholder: "订单来源", prop: "sourceType", width: 150, options: [
          { value: 1, label: '会员端' },
          { value: 2, label: '教练端' },
          { value: 3, label: '系统端' },
          { value: 4, label: '后台端' }
        ] },
        { type: "daterange", placeholder: "上课日期", prop: "dateRange", width: 260 },
      ],
      searchHandle: [
        { label: "搜索", type: "primary", handle: e => { this.pagination.offset = 1; this.getData(); } },
      ],
      tableHandles: [
        { label: "预约开门规则", type: "default", isShow: () => this.checkBtn('sys:about:info'), handle: () => this.openDoorRule() },
        { label: "门店上课码", type: "success", isShow: () => this.checkBtn('sys:privateAppointment:finish'), handle: () => { this.signVisible = true; this.signStoreId = this.searchData.storeId || null; this.refreshSignCode(); } },
        { label: "教练代约课", type: "primary", icon: "el-icon-plus", isShow: () => this.checkBtn('sys:privateAppointment:coachBook'), handle: e => this.openBook() },
      ],
      tableData: [],
      tableCols: [
        { label: "预约编号", prop: "appointmentNo", width: 180 },
        { label: "订单编号", prop: "orderNo", width: 180 },
        { label: "会员", prop: "memberName", formatter: e => (e.memberName || '') + ' ' + (e.memberMobile || '') },
        { label: "私教商品", prop: "productName" },
        { label: "关联权益", prop: "benefitNo", width: 170 },
        { label: "上课教练", prop: "coachName", width: 100 },
        { label: "上课门店", prop: "storeName" },
        { label: "预约日期", prop: "appointmentDate", width: 110 },
        { label: "上课时间", prop: "startTime", width: 120, formatter: e => (e.startTime || '') + '–' + (e.endTime || '') },
        { label: "消耗课时", prop: "consumedLessonCount", width: 80 },
        { label: "预约状态", prop: "appointmentStatus", width: 90, type: "html", html: e => this.statusTag(e.appointmentStatus) },
        { label: "来源", prop: "sourceType", width: 90, formatter: e => this.sourceText(e.sourceType) },
        { label: "扫码签课时间", prop: "finishAt", width: 160, formatter: e => e.finishAt || '-' },
        { label: "取消人", prop: "cancelActorName", width: 160, formatter: e => e.cancelActorName || '-' },
        { label: "预约时间", prop: "createdAt", width: 160, formatter: e => e.createdAt || '—' },
        { label: "备注", prop: "remark", width: 200, overflow: true, formatter: e => e.remark || '—' },
        {
          label: "操作",
          type: "button",
          width: 320,
          fixed: "right",
          btnList: [
            { label: "查看", type: "primary", size: "mini", handle: (row) => this.openDetail(row) },
            {
              label: "改签", type: "primary", size: "mini",
              isShow: () => this.checkBtn('sys:privateAppointment:coachBook'),
              disabled: (row) => !this.canReschedule(row),
              handle: (row) => this.openReschedule(row)
            },
            {
              label: "备注",
              type: "warning",
              size: "mini",
              isShow: () => this.checkBtn('sys:privateAppointment:remark'),
              handle: (row) => this.openRemark(row)
            },
            {
              label: "人工签课",
              type: "success",
              size: "mini",
              isShow: () => this.checkBtn('sys:privateAppointment:finish'),
              disabled: (row) => row.appointmentStatus != 1,
              handle: (row) => this.finish(row)
            },
            {
              label: "取消",
              type: "danger",
              size: "mini",
              isShow: () => this.checkBtn('sys:privateAppointment:cancel'),
              disabled: (row) => ![1, 5].includes(Number(row.appointmentStatus)),
              handle: (row) => this.openCancel(row)
            },
          ]
        },
      ],
      pagination: { limit: 10, offset: 1, total: 1 },
      trainingPreFields: [
        { key: 'physical', label: '课前体能查询' }, { key: 'sleep', label: '睡眠情况' },
        { key: 'precautions', label: '注意事项' }, { key: 'diet', label: '饮食情况' },
        { key: 'warmup', label: '热身项目' }, { key: 'pain', label: '肌肉疼痛' },
        { key: 'stretch', label: '伸展部位' }, { key: 'target', label: '目标肌群' }
      ],
      trainingCardioFields: [
        { key: 'name', label: '有氧运动' }, { key: 'duration', label: '持续时间' },
        { key: 'distance', label: '距离' }, { key: 'speed', label: '速度/阻力' }, { key: 'calories', label: '卡路里' }
      ],
      detailRequestSeq: 0,
      detailVisible: false,
      detail: null,
      cancelVisible: false,
      cancelRow: null,
      cancelReason: '',
      cancelLoading: false,
      remarkVisible: false,
      remarkRow: null,
      remarkText: '',
      remarkLoading: false,
      bookVisible: false,
      bookLoading: false,
      coachOptions: [],
      memberOptions: [],
      productOptions: [],
      bookingStoreOptions: [],
      bookingStoreLoading: false,
      bookingStoreSeq: 0,
      coachOptionLoading: false,
      memberOptionLoading: false,
      productOptionLoading: false,
      coachSearchSeq: 0,
      memberSearchSeq: 0,
      productSearchSeq: 0,
      bookForm: { coachId: '', memberId: '', productId: '', storeId: '', appointmentDate: '', startTime: '', endTime: '' },
      bookDateOptions: {
        // 只能选今天及以后
        disabledDate (time) {
          var today = new Date();
          today.setHours(0, 0, 0, 0);
          return time.getTime() < today.getTime();
        }
      },
    };
  },
  mounted() {
    this.getData();
    this.getStoreList();
  },
  beforeDestroy() { this.stopSignCode(); this.doorRuleSeq++; this.rescheduleSeq++; },
  deactivated() {
    this.signVisible = false; this.stopSignCode(); this.doorRuleVisible = false; this.doorRuleSeq++;
    this.rescheduleVisible = false; this.rescheduleSeq++; this.rescheduleLoading = false;
  },
  methods: {
    canReschedule(row) {
      // 原时段已过但尚未签课仍可改签，目标时间由后端按排班和有效期校验。
      return !!row && !!row.id && [1, 5].includes(Number(row.appointmentStatus));
    },
    openReschedule(row) {
      if (!this.canReschedule(row) || this.rescheduleLoading) return;
      this.rescheduleSeq++;
      this.rescheduleRow = row;
      this.rescheduleForm = { date: row.appointmentDate, startTime: (row.startTime || '').slice(0, 5) };
      this.rescheduleError = '';
      this.rescheduleVisible = true;
    },
    async submitReschedule() {
      if (this.rescheduleLoading || !this.rescheduleRow) return;
      if (!this.rescheduleForm.date || !this.rescheduleForm.startTime) {
        this.rescheduleError = '请填写新日期和开始时间';
        return;
      }
      const seq = ++this.rescheduleSeq;
      this.rescheduleLoading = true;
      this.rescheduleError = '';
      try {
        const res = await this.apis.privateAppointment_reschedule({
          appointmentId: this.rescheduleRow.id,
          date: this.rescheduleForm.date,
          startTime: this.rescheduleForm.startTime
        });
        if (seq !== this.rescheduleSeq) return;
        if (!res || res.code !== 0) throw new Error((res && res.msg) || '预约改签失败');
        this.$message.success('预约已改签');
        this.rescheduleVisible = false;
        this.getData();
      } catch (e) {
        if (seq === this.rescheduleSeq) this.rescheduleError = (e && e.message) || '预约改签失败，请稍后重试';
      } finally {
        if (seq === this.rescheduleSeq) this.rescheduleLoading = false;
      }
    },
    async openDoorRule() {
      this.doorRuleVisible = true;
      this.doorRuleLoading = true;
      this.doorRuleLoaded = false;
      this.doorRuleError = '';
      const seq = ++this.doorRuleSeq;
      try {
        const res = await this.apis.about_appointmentQrRule();
        if (seq !== this.doorRuleSeq || !this.doorRuleVisible) return;
        const enabled = res && res.data && res.data.appointmentQrEnabled;
        if (enabled == null || ![0, 1].includes(Number(enabled))) throw new Error('预约开门配置异常，请检查系统配置');
        this.doorRuleEnabled = Number(enabled);
        this.doorRuleLoaded = true;
      } catch (e) {
        if (seq === this.doorRuleSeq) this.doorRuleError = (e && e.message) || '预约开门规则加载失败';
      } finally {
        if (seq === this.doorRuleSeq) this.doorRuleLoading = false;
      }
    },
    async saveDoorRule() {
      if (this.doorRuleSaving || !this.doorRuleLoaded) return;
      this.doorRuleSaving = true;
      try {
        await this.apis.about_updateAppointmentQrRule({ appointmentQrEnabled: this.doorRuleEnabled });
        this.$message.success('预约开门规则已保存');
        this.doorRuleVisible = false;
      } catch (e) {
        this.doorRuleError = (e && e.message) || '预约开门规则保存失败';
      } finally {
        this.doorRuleSaving = false;
      }
    },
    stopSignCode() { clearTimeout(this.signTimer); this.signTimer = null; this.signSeq++; this.signCode = ''; this.signLoading = false; },
    async refreshSignCode() {
      this.stopSignCode();
      if (!this.signVisible || !this.signStoreId) return;
      const seq = this.signSeq;
      this.signLoading = true; this.signError = '';
      try {
        const res = await this.apis.privateAppointment_signCode({ storeId: this.signStoreId });
        if (seq !== this.signSeq || !this.signVisible) return;
        if (!res || res.code !== 0 || !res.data || !res.data.code) throw new Error((res && res.msg) || '上课码加载失败');
        this.signCode = res.data.code;
        this.signTimer = setTimeout(() => this.refreshSignCode(), 2500);
      } catch (e) {
        if (seq === this.signSeq) { this.signCode = ''; this.signError = (e && e.message) || '上课码加载失败，请刷新'; }
      } finally { if (seq === this.signSeq) this.signLoading = false; }
    },
    sourceText(type) {
      return Number(type) === 2 ? '教练端' : Number(type) === 3 ? '系统端' : Number(type) === 4 ? '后台端' : '会员端';
    },
    // 预约状态:1已预约蓝 / 3已完成绿 / 2已取消灰 / 4爽约红
    statusTag(status) {
      var map = {
        5: ['待教练确认', '#fdf6ec', '#E6A23C', '#faecd8'],
        1: ['已预约', '#ecf5ff', '#409EFF', '#d9ecff'],
        3: ['已签课', '#f0f9eb', '#67C23A', '#e1f3d8'],
        2: ['已取消', '#f4f4f5', '#909399', '#e9e9eb'],
        4: ['爽约', '#fef0f0', '#F56C6C', '#fde2e2']
      };
      var s = map[status] || ['未知', '#f4f4f5', '#909399', '#e9e9eb'];
      return '<span style="padding:2px 8px;border-radius:3px;font-size:12px;background:' + s[1] + ';color:' + s[2] + ';border:1px solid ' + s[3] + '">' + s[0] + '</span>';
    },
    async getData() {
      this.tableLoading = true;
      try {
        // daterange 绑定为 [起, 止] 数组,拆成后端要的 startDate/endDate
        var dr = this.searchData.dateRange || [];
        var res = await this.apis.privateAppointment_list({
          page: this.pagination.offset,
          limit: this.pagination.limit,
          memberKeyword: this.searchData.memberKeyword,
          coachName: this.searchData.coachName,
          storeId: this.searchData.storeId,
          appointmentStatus: this.searchData.appointmentStatus,
          sourceType: this.searchData.sourceType,
          startDate: dr[0] || '',
          endDate: dr[1] || ''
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
      this.searchForm[2].options = opts;
    },
    async openDetail(row) {
      const seq = ++this.detailRequestSeq;
      this.detail = null;
      this.detailVisible = true;
      try {
        const res = await this.apis.privateAppointment_info({ id: row.id });
        if (seq === this.detailRequestSeq) this.detail = (res && res.entity) || null;
      } catch (e) {
        if (seq === this.detailRequestSeq) this.$message.error('预约详情加载失败，请重新打开');
      }
    },
    // 完成核销
    finish(row) {
      this.$confirm('确认会员已经上课，人工完成签课并扣除对应课时？', '提示', {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(() => {
        return this.apis.privateAppointment_finish({ appointmentId: row.id });
      }).then((res) => {
        if (res && res.code === 0) {
          this.$message.success('签课完成');
          this.getData();
        }
      }).catch(() => { /* 取消或失败(拦截器已弹错) */ });
    },
    openCancel(row) {
      this.cancelRow = row;
      this.cancelReason = '';
      this.cancelVisible = true;
    },
    submitCancel() {
      this.cancelLoading = true;
      this.apis.privateAppointment_cancel({
        appointmentId: this.cancelRow.id,
        cancelReason: this.cancelReason
      }).then((res) => {
        if (res && res.code === 0) {
          this.$message.success('已取消预约');
          this.cancelVisible = false;
          this.getData();
        }
      }).catch(() => {}).then(() => {
        this.cancelLoading = false;
      });
    },
    openRemark(row) {
      this.remarkRow = row;
      this.remarkText = row.remark || '';
      this.remarkVisible = true;
    },
    async submitRemark() {
      if (!this.remarkRow) return;
      var remark = (this.remarkText || '').trim();
      if (remark.length > 500) {
        this.$message.warning('备注不能超过500个字符');
        return;
      }
      this.remarkLoading = true;
      try {
        var res = await this.apis.privateAppointment_remark({
          appointmentId: this.remarkRow.id,
          remark: remark
        });
        if (res && res.code === 0) {
          this.remarkRow.remark = remark;
          if (this.detail && this.detail.id === this.remarkRow.id) {
            this.detail.remark = remark;
          }
          this.$message.success(remark ? '备注保存成功' : '备注已清空');
          this.remarkVisible = false;
          this.getData();
        }
      } catch (e) {
        this.$message.error((e && e.message) || '备注保存失败，请稍后重试');
      } finally {
        this.remarkLoading = false;
      }
    },
    openBook() {
      this.resetBookingStores();
      this.bookForm = { coachId: '', memberId: '', productId: '', storeId: '', appointmentDate: '', startTime: '', endTime: '' };
      this.coachOptions = [];
      this.memberOptions = [];
      this.productOptions = [];
      this.coachSearchSeq++;
      this.memberSearchSeq++;
      this.productSearchSeq++;
      this.coachOptionLoading = false;
      this.memberOptionLoading = false;
      this.productOptionLoading = false;
      this.bookVisible = true;
    },
    coachOptionLabel(item) {
      var mobile = item.mobile ? ' ' + item.mobile : '';
      var stores = item.storeNames ? ' · ' + item.storeNames : '';
      return (item.coachName || '未命名教练') + mobile + '（ID:' + item.id + '）' + stores;
    },
    memberOptionLabel(item) {
      var phone = item.phone ? ' ' + item.phone : '';
      var store = item.storeName ? ' · ' + item.storeName : '';
      return (item.nickname || '未命名会员') + phone + '（ID:' + item.id + '）' + store;
    },
    productOptionLabel(item) {
      var duration = item.durationMinutes ? ' · ' + item.durationMinutes + '分钟' : '';
      var remaining = Number(item.lessonLimitType) === 2 ? ' · 不限次数'
        : (item.remainingLessons != null ? ' · 剩余' + item.remainingLessons + '课时' : '');
      return (item.productName || '未命名商品') + '（ID:' + item.id + '）' + duration + remaining;
    },
    onCoachChange() {
      this.resetBookingStores();
      // 可约商品和排班随教练变化，重新搜索会员及上课门店。
      this.bookForm.memberId = '';
      this.bookForm.productId = '';
      this.memberOptions = [];
      this.productOptions = [];
      this.memberSearchSeq++;
      this.productSearchSeq++;
      this.memberOptionLoading = false;
      this.productOptionLoading = false;
      this.loadProductOptions();
    },
    onMemberChange() {
      this.resetBookingStores();
      // 选中会员后只保留其当前可用权益商品;清空会员则恢复教练可预约商品。
      this.bookForm.productId = '';
      this.productOptions = [];
      this.productSearchSeq++;
      this.productOptionLoading = false;
      this.loadProductOptions();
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
        var res = await this.apis.privateAppointment_coachOptions({ keyword: value });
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
    async searchMemberOptions(keyword) {
      var value = (keyword || '').trim();
      var seq = ++this.memberSearchSeq;
      if (!value) {
        this.memberOptions = [];
        this.memberOptionLoading = false;
        return;
      }
      this.memberOptionLoading = true;
      try {
        var res = await this.apis.privateAppointment_memberOptions({
          keyword: value,
          coachId: this.bookForm.coachId || ''
        });
        if (seq === this.memberSearchSeq) {
          this.memberOptions = (res && res.list) || [];
        }
      } catch (e) {
        if (seq === this.memberSearchSeq) {
          this.memberOptions = [];
        }
      } finally {
        if (seq === this.memberSearchSeq) {
          this.memberOptionLoading = false;
        }
      }
    },
    async loadProductOptions() {
      var coachId = this.bookForm.coachId;
      var seq = ++this.productSearchSeq;
      if (!coachId) {
        this.bookForm.productId = '';
        this.productOptions = [];
        this.productOptionLoading = false;
        return;
      }
      this.productOptionLoading = true;
      try {
        var res = await this.apis.privateAppointment_productOptions({
          coachId: coachId,
          memberId: this.bookForm.memberId || ''
        });
        if (seq === this.productSearchSeq) {
          var options = (res && res.list) || [];
          this.productOptions = options;
          // 单一候选直接带入;多商品时由管理员明确选择。
          this.bookForm.productId = options.length === 1 ? options[0].id : '';
          this.loadBookingStores();
        }
      } catch (e) {
        if (seq === this.productSearchSeq) {
          this.bookForm.productId = '';
          this.productOptions = [];
        }
      } finally {
        if (seq === this.productSearchSeq) {
          this.productOptionLoading = false;
        }
      }
    },
    resetBookingStores() {
      this.bookingStoreSeq++;
      this.bookForm.storeId = '';
      this.bookingStoreOptions = [];
      this.bookingStoreLoading = false;
    },
    async loadBookingStores() {
      this.resetBookingStores();
      var seq = this.bookingStoreSeq;
      var f = this.bookForm;
      if (!f.coachId || !f.productId) return;
      this.bookingStoreLoading = true;
      try {
        var res = await this.apis.privateAppointment_bookingStores({
          coachId: f.coachId, productId: f.productId
        });
        if (seq === this.bookingStoreSeq) {
          var options = (res && res.list) || [];
          this.bookingStoreOptions = options;
          this.bookForm.storeId = options.length === 1 ? options[0].storeId : '';
        }
      } catch (e) {
        if (seq === this.bookingStoreSeq) this.$message.error('上课门店加载失败，请重新选择商品');
      } finally {
        if (seq === this.bookingStoreSeq) this.bookingStoreLoading = false;
      }
    },
    onBookStartTimeChange(val) {
      if (!val) return;
      var parts = String(val).split(':');
      if (parts.length !== 2) return;
      var startMin = Number(parts[0]) * 60 + Number(parts[1]);
      var prod = (this.productOptions || []).find(item => item.id === this.bookForm.productId);
      var duration = (prod && Number(prod.durationMinutes) > 0) ? Number(prod.durationMinutes) : 60;
      var endMin = Math.min(23 * 60 + 59, startMin + duration);
      if (!this.bookForm.endTime || this.bookForm.endTime <= val) {
        var hh = String(Math.floor(endMin / 60)).padStart(2, '0');
        var mm = String(endMin % 60).padStart(2, '0');
        this.bookForm.endTime = hh + ':' + mm;
      }
    },
    submitBook() {
      var f = this.bookForm;
      if (!f.coachId || !f.memberId || !f.productId || !f.storeId || !f.appointmentDate || !f.startTime || !f.endTime) {
        this.$message.warning('请完整填写教练/会员/商品/上课门店/日期/时段');
        return;
      }
      if (f.startTime >= f.endTime) {
        this.$message.warning('结束时间必须晚于开始时间');
        return;
      }
      // 管理端代预约不能预约已经过去的时间（后端同样校验）
      var startAt = new Date(f.appointmentDate.replace(/-/g, '/') + ' ' + f.startTime + ':00');
      if (!(startAt.getTime() > Date.now())) {
        this.$message.warning('不能预约已经过去的时间，请重新选择日期或开始时间');
        return;
      }
      this.bookLoading = true;
      this.apis.privateAppointment_coachBook({
        coachId: f.coachId,
        memberId: f.memberId,
        productId: f.productId,
        storeId: f.storeId,
        appointmentDate: f.appointmentDate,
        startTime: f.startTime,
        endTime: f.endTime
      }).then((res) => {
        if (res && res.code === 0) {
          this.$message.success('代约成功');
          this.bookVisible = false;
          this.getData();
        }
      }).catch(() => {}).then(() => {
        this.bookLoading = false;
      });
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
.training-plan { font-size:13px; color:#606266; }
.plan-heading { font-weight:bold; margin:18px 0 10px; }
.plan-field { display:flex; gap:12px; margin:10px 0; line-height:22px; }
.plan-field > span:first-child { flex:0 0 94px; color:#909399; }
.plan-field > span:last-child, .plan-text { white-space:pre-wrap; overflow-wrap:anywhere; min-width:0; }
.plan-cardio { padding:4px 12px; background:#f6f7f9; margin:10px 0; }
.plan-updated { color:#909399; margin-top:14px; }
.detail-wrap { padding: 0 20px 20px; }
.detail-section-title { font-weight: bold; color: #303133; margin: 18px 0 10px; padding-left: 8px; border-left: 3px solid #409EFF; }
.detail-row { line-height: 32px; color: #606266; }
.detail-row .lab { display: inline-block; color: #909399; margin-right: 8px; min-width: 66px; }
.remark-content { white-space: pre-wrap; word-break: break-all; }
.book-wrap { padding: 0 20px 20px; }
.book-footer { text-align: right; margin-top: 10px; }
</style>
