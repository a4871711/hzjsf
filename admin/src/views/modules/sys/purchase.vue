<template>
  <div>
    <div class="page-head">
      <h2 class="page-title">{{ activeTab === 'gift' ? '赠课记录' : '购买记录' }}</h2>
      <p class="page-sub">分期付款逐期显示；备注、隐藏和退款登记作用于整张订单，购买记录不允许删除；退款登记仅适用于已收款且仍有可登记金额的订单，已上课程会在登记后结算</p>
    </div>
    <!-- 顶部页签切换：区分正常购买记录与赠课记录独立展示和统计 -->
    <el-tabs v-model="activeTab" @tab-click="onTabChange">
      <el-tab-pane label="购买记录" name="purchase" />
      <el-tab-pane label="赠课记录" name="gift" />
    </el-tabs>
    <el-row :gutter="16" class="stat-row">
      <el-col :xs="12" :sm="6" v-for="(card, idx) in statCards" :key="idx">
        <el-card class="stat-card" shadow="hover">
          <div class="stat-label">{{ card.label }}</div>
          <div class="stat-value" :style="{ color: card.color }">{{ card.value }}</div>
          <div class="stat-unit">{{ card.unit }}</div>
        </el-card>
      </el-col>
    </el-row>
    <r-search ref="search" :searchData="searchData" :searchForm="searchForm" :searchHandle="searchHandle" />
    <r-table
      row-key="recordKey"
      :isSelection="false"
      :isHandle="false"
      :isPagination="true"
      :tableData="tableData"
      :tableCols="tableCols"
      :tablePage="pagination"
      :loading="tableLoading"
      @refresh="page()" />

    <el-dialog title="编辑订单备注" :visible.sync="remarkVisible" width="500px" :append-to-body="true" :close-on-click-modal="false" :close-on-press-escape="!remarkLoading" :show-close="!remarkLoading">
      <p>订单编号：{{ remarkRow && remarkRow.orderNo }}</p>
      <el-input v-model="remarkValue" type="textarea" :rows="4" maxlength="255" :disabled="remarkLoading" placeholder="请输入备注，留空可清除原备注" />
      <span slot="footer">
        <el-button :disabled="remarkLoading" @click="remarkVisible = false">取消</el-button>
        <el-button type="primary" :loading="remarkLoading" @click="saveRemark">保存</el-button>
      </span>
    </el-dialog>

    <el-dialog title="修改结算金额" :visible.sync="settlementVisible" width="500px" :append-to-body="true" :close-on-click-modal="false" :close-on-press-escape="!settlementLoading" :show-close="!settlementLoading">
      <div v-if="settlementRow" class="refund-tip">
        <p>订单编号：<b>{{ settlementRow.orderNo }}</b></p>
        <p>实付金额：<b>{{ money(settlementRow.paidAmount) }}</b>　当前结算金额：<b>{{ money(settlementRow.settlementAmount) }}</b></p>
      </div>
      <el-form label-width="100px" size="medium">
        <el-form-item label="结算金额" required>
          <el-input v-model="settlementValue" :disabled="settlementLoading" placeholder="0至99999999.99，可大于或小于商品售卖金额" style="width:320px">
            <template slot="prepend">¥</template>
          </el-input>
          <div style="color:#909399;font-size:12px;line-height:18px;margin-top:6px">结算金额默认等于商品售卖金额，可修改，可大于或小于商品售卖金额；修改后将用于后续按节/周期结算。</div>
        </el-form-item>
      </el-form>
      <span slot="footer">
        <el-button :disabled="settlementLoading" @click="settlementVisible = false">取消</el-button>
        <el-button type="primary" :loading="settlementLoading" @click="saveSettlementAmount">确认修改</el-button>
      </span>
    </el-dialog>

    <!-- 后台手工建单：直接生成已结清订单，不发起第三方支付。 -->
    <el-dialog title="新增购买记录" :visible.sync="createVisible" width="620px" :append-to-body="true">
      <el-alert
        title="该操作会直接生成已结清订单，并同步创建私教权益、销量、收支和提成等本地数据。"
        type="warning"
        :closable="false"
        show-icon
        class="create-alert" />
      <el-form ref="createForm" :model="createForm" :rules="createRules" label-width="110px" size="medium">
        <el-form-item label="会员" prop="memberId">
          <el-select
            v-model="createForm.memberId"
            filterable
            remote
            clearable
            :remote-method="searchCreateMembers"
            :loading="memberLoading"
            placeholder="输入会员姓名、手机号或ID"
            style="width:420px">
            <el-option
              v-for="item in memberOptions"
              :key="item.id"
              :label="(item.name || '未命名') + '（' + (item.mobile || '无手机号') + '）'"
              :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="购买门店" prop="storeId">
          <el-select
            v-model="createForm.storeId"
            filterable
            clearable
            placeholder="请选择购买门店"
            style="width:420px"
            @change="onCreateStoreChange">
            <el-option v-for="item in storeOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="私教商品" prop="productId">
          <el-select
            v-model="createForm.productId"
            filterable
            remote
            clearable
            :disabled="!createForm.storeId"
            :remote-method="searchCreateProducts"
            :loading="productLoading"
            placeholder="请先选择门店，再输入商品名称或ID"
            style="width:420px"
            @change="onCreateProductChange"
            @visible-change="onCreateProductVisible">
            <el-option
              v-for="item in productOptions"
              :key="item.id"
              :label="item.productName + '（' + item.lessonCount + '课时，¥' + item.salePrice + '）'"
              :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="销售人">
          <el-select
            v-model="createForm.coachId"
            filterable
            remote
            clearable
            :disabled="!createForm.productId"
            :remote-method="searchCreateCoaches"
            :loading="coachLoading"
            placeholder="选填；商品仅配置一名可用销售人时自动归属"
            style="width:420px"
            @visible-change="onCreateCoachVisible">
            <el-option
              v-for="item in coachOptions"
              :key="item.id"
              :label="item.coachName + (item.mobile ? '（' + item.mobile + '）' : '')"
              :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="实付金额" prop="paidAmount">
          <el-input v-model="createForm.paidAmount" placeholder="0至99999999.99，最多两位小数" style="width:420px" @input="onCreatePaidAmountInput">
            <template slot="prepend">¥</template>
          </el-input>
        </el-form-item>
        <el-form-item label="结算金额" prop="settlementAmount">
          <el-input v-model="createForm.settlementAmount" placeholder="默认商品售卖金额，可大于或小于售卖金额" style="width:420px" @input="onCreateSettlementAmountInput">
            <template slot="prepend">¥</template>
          </el-input>
          <div style="color:#909399;font-size:12px;line-height:18px;margin-top:4px">默认等于商品售卖/实付金额，可修改，可大于或小于商品售卖金额</div>
        </el-form-item>
        <el-form-item label="支付方式" prop="payMethod">
          <el-select v-model="createForm.payMethod" placeholder="选择已实际收款的方式" style="width:420px">
            <el-option label="支付宝" :value="12" />
            <el-option label="POS" :value="15" />
            <el-option label="现金" :value="16" />
            <el-option label="门店二维码" :value="17" />
          </el-select>
        </el-form-item>
        <el-form-item label="购买时间" prop="purchasedAt">
          <el-date-picker
            v-model="createForm.purchasedAt"
            type="datetime"
            value-format="yyyy-MM-dd HH:mm:ss"
            placeholder="可选择昨天或过去的任意购买时间"
            style="width:420px" />
          <div style="color:#909399;font-size:12px;line-height:18px;margin-top:4px">后台创建订单可自由填写过去或当前的购买时间，订单创建时间自动记录系统生成时间</div>
        </el-form-item>
        <el-form-item label="备注">
          <el-input
            v-model="createForm.remark"
            type="textarea"
            :rows="3"
            maxlength="247"
            show-word-limit
            placeholder="选填，将自动标记为后台手工新增"
            style="width:420px" />
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="createLoading" @click="submitCreate">确认新增</el-button>
      </div>
    </el-dialog>

    <!-- 订单详情抽屉:双列字段 + 权益课时 + 券快照 -->
    <el-drawer title="订单详情" :visible.sync="detailVisible" size="640px" :append-to-body="true">
      <div class="detail-wrap" v-if="detail">
        <div v-if="paymentDetail">
          <div class="detail-section-title">本次购买记录</div>
          <el-row class="detail-row">
            <el-col :span="12"><span class="lab">是否分期</span>{{ installmentText(paymentDetail.installmentPeriod) }}</el-col>
            <el-col :span="12"><span class="lab">本次实付</span>{{ money(paymentDetail.recordPaidAmount) }}</el-col>
          </el-row>
          <el-row class="detail-row">
            <el-col :span="24"><span class="lab">支付单号</span>{{ paymentDetail.paymentOrderNo || '—' }}</el-col>
            <el-col :span="24"><span class="lab">支付时间</span>{{ paymentDetail.recordPaidAt || '—' }}</el-col>
          </el-row>
        </div>
        <div class="detail-section-title">关联使用账号</div>
        <p>购买人 {{ detail.memberName }} 默认关联；其他账号共用课时，仅购买人可见订单及分期账单。</p>
        <el-table :data="detail.sharedAccounts || []" size="small" border>
          <el-table-column label="会员ID" prop="memberId" width="100" />
          <el-table-column label="昵称" prop="nickname" />
          <el-table-column label="手机号" prop="phone" />
          <el-table-column v-if="checkBtn('sys:privateOrder:save')" label="操作" width="90">
            <template slot-scope="scope"><el-button type="text" class="text-danger" @click="removeSharedAccount(scope.row)">删除关联</el-button></template>
          </el-table-column>
        </el-table>
        <div v-if="checkBtn('sys:privateOrder:save')" style="display:flex;gap:10px;margin-top:12px">
          <el-input v-model="sharedAccountInput" maxlength="20" placeholder="输入已注册手机号或会员ID" />
          <el-button type="primary" :loading="sharedAccountLoading" @click="addSharedAccount">添加关联</el-button>
        </div>
        <div class="detail-section-title">整单信息</div>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">订单编号</span>{{ detail.orderNo || '—' }}</el-col>
          <el-col :span="12"><span class="lab">订单状态</span><span v-html="orderStatusTag(detail.orderStatus)"></span></el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">订单来源</span>{{ detail.sourceName || '—' }}</el-col>
          <el-col :span="12"><span class="lab">销售人</span>{{ detail.salesCoachName || '系统' }}</el-col>
          <el-col :span="12"><span class="lab">备注</span>{{ detail.remark || '—' }}</el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">会员</span>{{ detail.memberName || '—' }}</el-col>
          <el-col :span="12"><span class="lab">手机号</span>{{ detail.memberMobile || '—' }}</el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">购买商品</span>{{ detail.productName || '—' }}</el-col>
          <el-col :span="12"><span class="lab">商品类型</span>{{ detail.productTypeName || '—' }}</el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">服务类型</span>{{ serviceTypeText(detail.serviceType) }}</el-col>
          <el-col :span="12"><span class="lab">购买门店</span>{{ detail.storeName || '—' }}</el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">课时数</span>{{ detail.lessonCount }}</el-col>
          <el-col :span="12"><span class="lab">单次时长</span>{{ detail.durationMinutes }} 分钟</el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">有效期</span>{{ validityText(detail.validityDays) }}</el-col>
          <el-col :span="12"><span class="lab">支付方式</span>{{ payMethodText(detail.payMethod) }}</el-col>
        </el-row>

        <div class="detail-section-title">金额</div>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">原价</span>{{ money(detail.originalAmount) }}</el-col>
          <el-col :span="12"><span class="lab">优惠合计</span>{{ money(detail.discountAmount) }}</el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">应付</span>{{ money(detail.payableAmount) }}</el-col>
          <el-col :span="12"><span class="lab">实付</span>{{ money(detail.paidAmount) }}</el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">结算金额</span>{{ money(detail.settlementAmount != null ? detail.settlementAmount : detail.paidAmount) }}</el-col>
          <el-col :span="12"><span class="lab">累计退款</span><span :class="{ 'text-danger': detail.refundAmount > 0 }">{{ money(detail.refundAmount) }}</span></el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="24"><span class="lab">营销活动</span>{{ marketingText(detail.marketingType) }}<span v-if="detail.marketingActivityName">（{{ detail.marketingActivityName }}）</span></el-col>
        </el-row>

        <template v-if="detail.installmentPlan">
          <div class="detail-section-title">分期账单</div>
          <el-table :data="detail.installmentBills || []" border size="small">
            <el-table-column label="期数" width="65"><template slot-scope="scope">第{{ scope.row.periodNo }}期</template></el-table-column>
            <el-table-column label="状态" min-width="110"><template slot-scope="scope">{{ installmentBillStatus(scope.row.status) }}</template></el-table-column>
            <el-table-column label="应付" width="85"><template slot-scope="scope">{{ money(scope.row.dueAmount) }}</template></el-table-column>
            <el-table-column label="实付" width="85"><template slot-scope="scope">{{ money(scope.row.paidAmount) }}</template></el-table-column>
            <el-table-column label="支付时间" min-width="150"><template slot-scope="scope">{{ installmentPaidTime(scope.row.paidTime) }}</template></el-table-column>
          </el-table>
        </template>

        <div class="detail-section-title">优惠券</div>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">券名称</span>{{ detail.couponName || '未使用' }}</el-col>
          <el-col :span="12"><span class="lab">券抵扣</span>{{ money(detail.couponDiscountAmount) }}</el-col>
        </el-row>

        <div class="detail-section-title">关联权益（课时账本）</div>
        <template v-if="detail.benefitId">
          <el-row class="detail-row">
            <el-col :span="12"><span class="lab">权益编号</span>{{ detail.benefitNo || '—' }}</el-col>
            <el-col :span="12"><span class="lab">权益状态</span><span v-html="benefitStatusTag(detail.benefitStatus, detail.expireAt)"></span></el-col>
          </el-row>
          <el-row class="detail-row">
            <el-col :span="6"><span class="lab">总课时</span>{{ detail.totalLessons }}</el-col>
            <el-col :span="6"><span class="lab">已用</span>{{ detail.usedLessons }}</el-col>
            <el-col :span="6"><span class="lab">冻结</span>{{ detail.frozenLessons }}</el-col>
            <el-col :span="6"><span class="lab">剩余</span>{{ detail.remainingLessons }}</el-col>
          </el-row>
          <el-row class="detail-row">
            <el-col :span="24"><span class="lab">到期日期</span>{{ detail.expireAt ? String(detail.expireAt).slice(0, 10) : '长期有效' }}</el-col>
          </el-row>
        </template>
        <div v-else class="detail-empty">暂无关联权益（订单未支付或已取消）</div>

        <div class="detail-section-title">时间</div>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">订单创建时间</span>{{ detail.createdAt || '—' }}</el-col>
          <el-col :span="12"><span class="lab">购买/支付时间</span>{{ detail.paidAt || detail.createdAt || '—' }}</el-col>
        </el-row>
        <el-row class="detail-row">
          <el-col :span="12"><span class="lab">结清时间</span>{{ detail.settledAt || '—' }}</el-col>
          <el-col :span="12"><span class="lab">退款时间</span>{{ detail.refundAt || '—' }}</el-col>
        </el-row>
      </div>
    </el-drawer>

    <!-- 退款登记终结订单和剩余权益，并结算已完成课程；支付渠道退款仍由人工处理。 -->
    <el-dialog title="退款登记" :visible.sync="refundVisible" width="520px" :append-to-body="true">
      <el-alert
        title="登记退费后订单结算结束，未结金额清零，剩余权益和未上预约关闭，已上课程按规则结算；本操作不会向微信等支付渠道发起实际退款。"
        type="warning"
        :closable="false"
        show-icon
        class="refund-alert" />
      <div v-if="refundRow" class="refund-tip">
        <p>订单编号：<b>{{ refundRow.orderNo }}</b></p>
        <p>已付金额：<b>{{ money(refundRow.paidAmount) }}</b>　已登记退款：<b class="text-danger">{{ money(refundRow.refundAmount) }}</b>　剩余可登记：<b>{{ money(refundableAmount) }}</b></p>
      </div>
      <el-form :model="refundForm" label-width="110px" size="medium">
        <el-form-item label="登记金额" required>
          <el-input v-model="refundForm.refundAmount" placeholder="不可超过剩余可登记金额" style="width:280px"></el-input>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="refundForm.remark" type="textarea" :rows="3" maxlength="200" show-word-limit placeholder="退款登记原因/备注" style="width:280px"></el-input>
        </el-form-item>
      </el-form>
      <div slot="footer">
        <el-button @click="refundVisible = false">取消</el-button>
        <el-button type="primary" :loading="refundLoading" @click="submitRefund">确认登记</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script>
export default {
  components: {},
  data() {
    return {
      // 当前激活页签：purchase-购买记录(不含赠课)，gift-赠课记录
      activeTab: 'purchase',
      tableLoading: false,
      exporting: false,
      searchData: {
        orderNo: '',
        memberKeyword: '',
        salesCoachName: '',
        storeId: '',
        marketingType: '',
        productTypeId: '',
        orderStatus: '',
        dateRange: []
      },
      searchForm: [
        { type: "input", placeholder: "订单编号", prop: "orderNo", width: 200 },
        { type: "input", placeholder: "会员姓名/手机号", prop: "memberKeyword", width: 200 },
        { type: "input", placeholder: "销售人", prop: "salesCoachName", width: 160 },
        { type: "select", placeholder: "购买门店", prop: "storeId", width: 180, options: [] },
        { type: "select", placeholder: "营销活动", prop: "marketingType", width: 160, options: [
          { value: 0, label: '普通购买' },
          { value: 1, label: '拼团' },
          { value: 2, label: '限时秒杀' }
        ] },
        { type: "select", placeholder: "订单状态", prop: "orderStatus", width: 160, options: [
          { value: 0, label: '待支付' },
          { value: 1, label: '首付已付' },
          { value: 2, label: '已结清' },
          { value: 3, label: '已取消' },
          { value: 4, label: '已退款' }
        ] },
        { type: "daterange", placeholder: "购买时间", prop: "dateRange", width: 260 },
        { type: "select", placeholder: "商品类型", prop: "productTypeId", width: 150, options: [] },
      ],
      searchHandle: [
        // 搜索时重置回第 1 页,避免翻页后再加筛选停在越界空页
        { label: "搜索", type: "primary", handle: e => { this.pagination.offset = 1; this.getData(); } },
        { label: "新增购买", type: "success", icon: "el-icon-plus", isShow: () => this.checkBtn('sys:privateOrder:save'), handle: e => this.openCreate() },
        { label: "导出", type: "primary", icon: "el-icon-download", handle: e => this.exportData() },
      ],
      tableData: [],
      orderStats: {
        orderCount: 0,
        paidOrderCount: 0,
        paidAmount: 0,
        refundAmount: 0
      },
      visibilityUpdatingId: null,
      remarkVisible: false,
      remarkLoading: false,
      remarkRow: null,
      remarkValue: '',
      settlementVisible: false,
      settlementLoading: false,
      settlementRow: null,
      settlementValue: '',
      settlementAmountTouched: false,
      tableCols: [
        { label: "订单编号", prop: "orderNo", width: 180 },
        { label: "订单来源", prop: "orderSource", width: 90, formatter: e => e.sourceName || '—' },
        { label: "会员", prop: "memberName", formatter: e => (e.memberName || '') + ' ' + (e.memberMobile || '') },
        { label: "销售人", prop: "salesCoachName", width: 110, formatter: e => e.salesCoachName || '系统' },
        { label: "购买商品", prop: "productName" },
        { label: "商品类型", prop: "productTypeName", width: 120 },
        { label: "服务类型", prop: "serviceType", width: 90, formatter: e => this.serviceTypeText(e.serviceType) },
        { label: "购买门店", prop: "storeName" },
        { label: "会员类型", prop: "benefitVipCardId", width: 90, formatter: e => this.memberTypeText(e) },
        { label: "是否分期", prop: "installmentPeriod", width: 100, formatter: e => this.installmentText(e.installmentPeriod) },
        { label: "支付方式", prop: "payMethod", width: 90, formatter: e => this.payMethodText(e.payMethod) },
        { label: "本次实付", prop: "recordPaidAmount", width: 100, formatter: e => this.money(e.recordPaidAmount) },
        { label: "结算金额", prop: "settlementAmount", width: 100, formatter: e => this.money(e.settlementAmount != null ? e.settlementAmount : e.paidAmount) },
        { label: "整单累计退款", prop: "refundAmount", width: 120, type: "html", html: e => e.refundAmount > 0 ? '<span style="color:#F56C6C">' + this.money(e.refundAmount) + '</span>' : this.money(e.refundAmount) },
        { label: "备注", prop: "remark", width: 180, formatter: e => e.remark || '—' },
        { label: "课时(剩余/总)", prop: "remainingLessons", width: 110, formatter: e => this.showBenefitLedger(e) ? (Number(e.lessonLimitType) === 2 ? '不限总课次' : e.remainingLessons + '/' + e.totalLessons) : '—' },
        { label: "到期日期", prop: "expireAt", width: 160, formatter: e => this.showBenefitLedger(e) ? (e.expireAt ? String(e.expireAt).slice(0, 10) : '长期') : '—' },
        { label: "订单状态", prop: "orderStatus", width: 90, type: "html", html: e => this.orderStatusTag(e.orderStatus) },
        { label: "客户端显示", prop: "clientHidden", width: 100, formatter: e => Number(e.clientHidden) === 1 ? "已隐藏" : "显示中" },
        { label: "订单创建时间", prop: "createdAt", width: 160, formatter: e => e.createdAt || '—' },
        { label: "购买时间", prop: "recordPurchasedAt", width: 160, formatter: e => e.recordPurchasedAt || '—' },
        {
          label: "操作",
          type: "button",
          width: 430,
          fixed: "right",
          btnList: [
            { label: "编辑备注", type: "primary", size: "mini", isShow: () => this.checkBtn('sys:privateOrder:save'), handle: row => this.openRemark(row) },
            { label: "修改", type: "warning", size: "mini", isShow: (row) => this.checkBtn('sys:privateOrder:editSettlementAmount') && Number(row.orderSource) !== 1, handle: row => this.openSettlementAmount(row) },
            { label: "详情", type: "primary", size: "mini", handle: (row) => this.openDetail(row) },
            {
              label: row => this.refundButtonText(row),
              type: "danger",
              size: "mini",
              isShow: (row) => this.checkBtn('sys:privateOrder:refund') && Number(row.orderSource) !== 1,
              // 后台手工订单和用户购买订单都可登记；赠送单无实付金额不展示按钮。
              disabled: row => !this.canRecordRefund(row),
              handle: (row) => this.openRefund(row)
            },
            {
              label: "删除",
              type: "danger",
              size: "mini",
              isShow: () => this.checkBtn('sys:privateOrder:delete'),
              disabled: () => true,
              handle: (row) => this.deleteOrder(row)
            },
            {
              label: "隐藏", type: "warning", size: "mini",
              isShow: (row) => this.checkBtn('sys:privateOrder:delete') && Number(row.clientHidden) !== 1,
              disabled: (row) => this.visibilityUpdatingId === row.id,
              handle: (row) => this.setClientVisibility(row, 1)
            },
            {
              label: "恢复显示", type: "primary", size: "mini",
              isShow: (row) => this.checkBtn('sys:privateOrder:delete') && Number(row.clientHidden) === 1,
              disabled: (row) => this.visibilityUpdatingId === row.id,
              handle: (row) => this.setClientVisibility(row, 0)
            },
          ]
        },
      ],
      pagination: { limit: 10, offset: 1, total: 1 },
      sharedAccountInput: "", sharedAccountLoading: false,
      detailVisible: false,
      paymentDetail: null,
      detail: null,
      refundVisible: false,
      refundRow: null,
      refundLoading: false,
      refundForm: { refundAmount: '', remark: '' },
      createVisible: false,
      createLoading: false,
      memberLoading: false,
      productLoading: false,
      coachLoading: false,
      memberOptions: [],
      productOptions: [],
      coachOptions: [],
      storeOptions: [],
      deletingId: null,
      createForm: {
        memberId: '',
        storeId: '',
        productId: '',
        coachId: '',
        paidAmount: '',
        settlementAmount: '',
        payMethod: '',
        purchasedAt: '',
        remark: ''
      },
      createRules: {
        memberId: [{ required: true, message: '请选择会员', trigger: 'change' }],
        storeId: [{ required: true, message: '请选择购买门店', trigger: 'change' }],
        productId: [{ required: true, message: '请选择私教商品', trigger: 'change' }],
        paidAmount: [{ required: true, message: '请输入实付金额', trigger: 'blur' }],
        settlementAmount: [{ required: true, message: '请输入结算金额', trigger: 'blur' }],
        payMethod: [{ required: true, message: '请选择支付方式', trigger: 'change' }],
        purchasedAt: [{ required: true, message: '请选择购买时间', trigger: 'change' }]
      },
    };
  },
  computed: {
    statCards() {
      var stats = this.orderStats || {};
      var money = function(value) {
        var amount = Number(value);
        return '¥' + (isFinite(amount) ? amount : 0).toFixed(2);
      };
      // 根据当前页签展示对应统计卡片文案
      var countLabel = this.activeTab === 'gift' ? '赠课记录数（筛选结果）' : '购买记录数（筛选结果）';
      return [
        { label: countLabel, value: Number(stats.orderCount) || 0, unit: '单', color: '#409EFF' },
        { label: '已支付记录', value: Number(stats.paidOrderCount) || 0, unit: '单', color: '#67C23A' },
        { label: '实付金额', value: money(stats.paidAmount), unit: '', color: '#E6A23C' },
        { label: '整单退款（去重）', value: money(stats.refundAmount), unit: '', color: '#F56C6C' }
      ];
    },
    // 退款登记只按真实收款控制上限，不因赠课或权益状态改变登记金额。
    refundableAmount() {
      if (!this.refundRow) return 0;
      var paid = Number(this.refundRow.paidAmount || 0);
      var v = paid - Number(this.refundRow.refundAmount || 0);
      return v > 0 ? v : 0;
    }
  },
  mounted() {
    this.getData();
    this.getStoreList();
    this.apis.ptProductType_options().then(res => {
      this.searchForm.find(item => item.prop === 'productTypeId').options = (res.list || []).map(item => ({ value: item.id, label: item.typeName }));
    });
  },
  methods: {
    canRecordRefund(row) {
      const status = Number(row && row.orderStatus);
      return (status === 1 || status === 2) &&
        Number(row.paidAmount || 0) > Number(row.refundAmount || 0);
    },
    refundButtonText(row) {
      const status = Number(row && row.orderStatus);
      if (status === 0) return '待支付';
      if (status === 3) return '已取消';
      if (status === 4) return '已退款';
      if (status !== 1 && status !== 2) return '不可登记';
      if (Number(row.paidAmount || 0) <= 0) return '无实付';
      return this.canRecordRefund(row) ? '退款登记' : '无可退额';
    },
    installmentBillStatus(status) {
      return ({ 0: '待支付', 1: '已支付', 2: '已逾期，待支付', 3: '已关闭' })[Number(status)] || '状态未知';
    },
    installmentPaidTime(value) {
      if (!value) return '—';
      const date = new Date(typeof value === 'string' ? value.replace(/-/g, '/') : value);
      if (isNaN(date.getTime())) return String(value);
      const pad = n => String(n).padStart(2, '0');
      return date.getFullYear() + '-' + pad(date.getMonth() + 1) + '-' + pad(date.getDate()) + ' ' + pad(date.getHours()) + ':' + pad(date.getMinutes());
    },
    money(v) {
      return (v === null || v === undefined || v === '') ? '¥0.00' : '¥' + v;
    },
    serviceTypeText(t) {
      return t == 1 ? '一对一' : (t == 2 ? '一对多' : '—');
    },
    validityText(days) {
      return (days == -1) ? '长期有效' : (days != null ? days + ' 天' : '—');
    },
    installmentText(period) {
      return Number(period) > 0 ? '第' + period + '期' : '否';
    },
    payMethodText(m) {
      var map = { 1: '微信', 2: '支付宝', 3: '储值', 4: '微信', 9: '其他', 12: '支付宝', 15: 'POS', 16: '现金', 17: '门店二维码' };
      return map[m] || '—';
    },
    // 待支付和已取消订单尚无有效课时权益，列表不展示课时与到期日期。
    showBenefitLedger(order) {
      var status = Number(order && order.orderStatus);
      return !!(order && order.benefitId) && status !== 0 && status !== 3;
    },
    memberTypeText(order) {
      return order && order.benefitVipCardId !== null && order.benefitVipCardId !== undefined && order.benefitVipCardId !== ''
        ? '权益会员'
        : '普通会员';
    },
    marketingText(t) {
      var map = { 0: '普通', 1: '拼团', 2: '秒杀' };
      return map[t] || '—';
    },
    // 订单状态:0待支付灰 / 1首付已付蓝 / 2已结清绿 / 3已取消灰 / 4已退款红
    orderStatusTag(status) {
      var map = {
        0: ['待支付', '#f4f4f5', '#909399', '#e9e9eb'],
        1: ['首付已付', '#ecf5ff', '#409EFF', '#d9ecff'],
        2: ['已结清', '#f0f9eb', '#67C23A', '#e1f3d8'],
        3: ['已取消', '#f4f4f5', '#909399', '#e9e9eb'],
        4: ['已退款', '#fef0f0', '#F56C6C', '#fde2e2']
      };
      var s = map[status] || ['未知', '#f4f4f5', '#909399', '#e9e9eb'];
      return '<span style="padding:2px 8px;border-radius:3px;font-size:12px;background:' + s[1] + ';color:' + s[2] + ';border:1px solid ' + s[3] + '">' + s[0] + '</span>';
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
    // 权益状态:1生效中绿 / 2已用完灰 / 3已过期橙 / 4已退款红 / 5请假中蓝
    benefitStatusTag(status, expireAt) {
      if (Number(status) === 1 && this.isBenefitExpired(expireAt)) {
        status = 3;
      }
      var map = {
        1: ['生效中', '#f0f9eb', '#67C23A', '#e1f3d8'],
        2: ['已用完', '#f4f4f5', '#909399', '#e9e9eb'],
        3: ['已过期', '#fdf6ec', '#E6A23C', '#faecd8'],
        4: ['已退款', '#fef0f0', '#F56C6C', '#fde2e2'],
        5: ['请假中', '#ecf5ff', '#409EFF', '#d9ecff']
      };
      var s = map[status] || ['—', '#f4f4f5', '#909399', '#e9e9eb'];
      return '<span style="padding:2px 8px;border-radius:3px;font-size:12px;background:' + s[1] + ';color:' + s[2] + ';border:1px solid ' + s[3] + '">' + s[0] + '</span>';
    },
    // 切换购买记录/赠课记录页签时重置分页并重新拉取数据
    onTabChange() {
      this.pagination.offset = 1;
      this.getData();
    },
    buildListParams(page, limit) {
      var dr = this.searchData.dateRange || [];
      var params = {
        // 按当前页签传入订单来源：0正常购买，1赠送
        orderSource: this.activeTab === 'gift' ? 1 : 0,
        orderNo: this.searchData.orderNo,
        memberKeyword: this.searchData.memberKeyword,
        salesCoachName: this.searchData.salesCoachName.trim(),
        storeId: this.searchData.storeId,
        marketingType: this.searchData.marketingType,
        productTypeId: this.searchData.productTypeId,
        orderStatus: this.searchData.orderStatus,
        startTime: dr[0] || '',
        endTime: dr[1] || ''
      };
      if (page !== undefined && page !== null) {
        params.page = page;
        params.limit = limit;
      }
      return params;
    },
    async getData() {
      this.tableLoading = true;
      try {
        var res = await this.apis.privateOrder_list(
          this.buildListParams(this.pagination.offset, this.pagination.limit)
        );
        var list = (res.page && res.page.list) || [];
        this.tableData = list;
        this.pagination.total = res.page ? res.page.totalCount : 0;
        this.orderStats = Object.assign({
          orderCount: 0,
          paidOrderCount: 0,
          paidAmount: 0,
          refundAmount: 0
        }, res.stats || {});
      } finally {
        this.tableLoading = false;
      }
    },
    async exportData() {
      if (this.exporting) {
        this.$message.warning('正在导出，请勿重复操作');
        return;
      }
      this.exporting = true;
      try {
        var response = await this.apis.privateOrder_export(this.buildListParams());
        var contentType = response.headers['content-type'] || '';
        if (contentType.indexOf('application/json') !== -1) {
          throw new Error('后端未返回 Excel 文件');
        }
        var disposition = response.headers['content-disposition'] || '';
        var fileName = '私教购买记录.xlsx';
        var utf8Match = /filename\*=UTF-8''([^;]+)/i.exec(disposition);
        var legacyMatch = /filename="?([^";]+)"?/i.exec(disposition);
        if (utf8Match) {
          fileName = decodeURIComponent(utf8Match[1]);
        } else if (legacyMatch) {
          fileName = legacyMatch[1];
        }
        var blob = new Blob([response.data], {
          type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
        });
        var downloadUrl = window.URL.createObjectURL(blob);
        var link = document.createElement('a');
        link.href = downloadUrl;
        link.download = fileName;
        document.body.appendChild(link);
        link.click();
        document.body.removeChild(link);
        window.URL.revokeObjectURL(downloadUrl);
        this.$message.success('导出成功');
      } catch (error) {
        this.$message.error('导出失败，请稍后重试');
      } finally {
        this.exporting = false;
      }
    },
    page() {
      this.getData();
    },
    // 购买门店下拉
    async getStoreList() {
      var res = await this.apis.store_list({ page: 1, limit: 999 });
      var list = (res.page && res.page.list) || [];
      var opts = list.map(function (item) { return { value: item.storeAddrId, label: item.storeName }; });
      this.storeOptions = opts;
      this.searchForm.find(item => item.prop === 'storeId').options = opts;
    },
    nowDateTimeString() {
      var d = new Date();
      var pad = function (n) { return String(n).padStart(2, '0'); };
      return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate())
        + ' ' + pad(d.getHours()) + ':' + pad(d.getMinutes()) + ':' + pad(d.getSeconds());
    },
    openCreate() {
      this.createForm = {
        memberId: '',
        storeId: '',
        productId: '',
        coachId: '',
        paidAmount: '',
        settlementAmount: '',
        payMethod: '',
        purchasedAt: this.nowDateTimeString(),
        remark: ''
      };
      this.settlementAmountTouched = false;
      this.memberOptions = [];
      this.productOptions = [];
      this.coachOptions = [];
      this.createVisible = true;
      this.$nextTick(() => {
        if (this.$refs.createForm) this.$refs.createForm.clearValidate();
      });
    },
    onCreatePaidAmountInput(val) {
      if (!this.settlementAmountTouched) {
        this.createForm.settlementAmount = val;
      }
    },
    onCreateSettlementAmountInput() {
      this.settlementAmountTouched = true;
    },
    async searchCreateMembers(keyword) {
      var value = (keyword || '').trim();
      if (!value) {
        this.memberOptions = [];
        return;
      }
      this.memberLoading = true;
      try {
        var res = await this.apis.privateOrder_memberOptions({ keyword: value });
        this.memberOptions = (res && res.list) || [];
      } finally {
        this.memberLoading = false;
      }
    },
    async searchCreateProducts(keyword) {
      if (!this.createForm.storeId) {
        this.productOptions = [];
        return;
      }
      this.productLoading = true;
      try {
        var res = await this.apis.privateOrder_productOptions({
          storeId: this.createForm.storeId,
          keyword: (keyword || '').trim()
        });
        this.productOptions = (res && res.list) || [];
      } finally {
        this.productLoading = false;
      }
    },
    async searchCreateCoaches(keyword) {
      if (!this.createForm.storeId || !this.createForm.productId) {
        this.coachOptions = [];
        return;
      }
      this.coachLoading = true;
      try {
        var res = await this.apis.privateOrder_coachOptions({
          storeId: this.createForm.storeId,
          productId: this.createForm.productId,
          keyword: (keyword || '').trim()
        });
        this.coachOptions = (res && res.list) || [];
      } finally {
        this.coachLoading = false;
      }
    },
    onCreateStoreChange() {
      this.createForm.productId = '';
      this.createForm.coachId = '';
      this.createForm.paidAmount = '';
      this.createForm.settlementAmount = '';
      this.settlementAmountTouched = false;
      this.productOptions = [];
      this.coachOptions = [];
      if (this.createForm.storeId) this.searchCreateProducts('');
    },
    onCreateProductChange(productId) {
      this.createForm.coachId = '';
      this.coachOptions = [];
      var product = this.productOptions.find(function (item) { return item.id == productId; });
      var defaultPrice = product && product.salePrice != null ? String(product.salePrice) : '';
      this.createForm.paidAmount = defaultPrice;
      this.createForm.settlementAmount = defaultPrice;
      this.settlementAmountTouched = false;
      if (productId) this.searchCreateCoaches('');
    },
    onCreateProductVisible(visible) {
      if (visible && this.createForm.storeId && this.productOptions.length === 0) {
        this.searchCreateProducts('');
      }
    },
    onCreateCoachVisible(visible) {
      if (visible && this.createForm.productId && this.coachOptions.length === 0) {
        this.searchCreateCoaches('');
      }
    },
    submitCreate() {
      this.$refs.createForm.validate((valid) => {
        if (!valid) return;
        var amountText = String(this.createForm.paidAmount).trim();
        if (!/^\d+(\.\d{1,2})?$/.test(amountText)
            || Number(amountText) < 0 || Number(amountText) > 99999999.99) {
          this.$message.warning('实付金额须为0至99999999.99，且最多两位小数');
          return;
        }
        var settlementText = String(this.createForm.settlementAmount).trim();
        if (!/^\d+(\.\d{1,2})?$/.test(settlementText)
            || Number(settlementText) < 0 || Number(settlementText) > 99999999.99) {
          this.$message.warning('结算金额须为0至99999999.99，且最多两位小数');
          return;
        }
        this.createLoading = true;
        this.apis.privateOrder_save({
          memberId: this.createForm.memberId,
          storeId: this.createForm.storeId,
          productId: this.createForm.productId,
          coachId: this.createForm.coachId || null,
          paidAmount: amountText,
          settlementAmount: settlementText,
          payMethod: this.createForm.payMethod,
          purchasedAt: this.createForm.purchasedAt,
          remark: this.createForm.remark
        }).then((res) => {
          if (res && res.code === 0) {
            this.$message.success('新增成功，订单号：' + res.orderNo);
            this.createVisible = false;
            this.pagination.offset = 1;
            this.getData();
          }
        }).catch(() => { /* 失败提示由响应拦截器统一处理 */ }).then(() => {
          this.createLoading = false;
        });
      });
    },
    openSettlementAmount(row) {
      this.settlementRow = row;
      var current = row && row.settlementAmount != null ? row.settlementAmount : (row ? row.paidAmount : '');
      this.settlementValue = current != null && current !== '' ? String(current) : '';
      this.settlementVisible = true;
    },
    async saveSettlementAmount() {
      if (this.settlementLoading || !this.settlementRow) return;
      var amountText = String(this.settlementValue || '').trim();
      if (!/^\d+(\.\d{1,2})?$/.test(amountText)
          || Number(amountText) < 0 || Number(amountText) > 99999999.99) {
        this.$message.warning('结算金额须为0至99999999.99，且最多两位小数');
        return;
      }
      this.settlementLoading = true;
      try {
        var res = await this.apis.privateOrder_settlementAmount({
          orderId: this.settlementRow.id,
          settlementAmount: amountText
        });
        if (res && res.code === 0) {
          this.$message.success('结算金额已修改');
          this.settlementVisible = false;
          await this.getData();
        }
      } catch (error) {
        // 接口错误由公共拦截器提示
      } finally {
        this.settlementLoading = false;
      }
    },
    openRemark(row) {
      this.remarkRow = row;
      this.remarkValue = row.remark || '';
      this.remarkVisible = true;
    },
    async saveRemark() {
      if (this.remarkLoading || !this.remarkRow) return;
      this.remarkLoading = true;
      try {
        var res = await this.apis.privateOrder_remark({ orderId: this.remarkRow.id, remark: this.remarkValue });
        if (res && res.code === 0) {
          this.$message.success('备注已保存');
          this.remarkVisible = false;
          await this.getData();
        }
      } catch (error) {
        // 接口错误由公共拦截器提示，保留输入以便重试。
      } finally {
        this.remarkLoading = false;
      }
    },
    async addSharedAccount() {
      const account = this.sharedAccountInput.trim();
      if (!this.detail || this.sharedAccountLoading) return;
      if (!/^[0-9]{1,20}$/.test(account)) { this.$message.warning('请输入注册手机号或会员ID'); return; }
      const orderId = this.detail.id;
      this.sharedAccountLoading = true;
      try {
        const res = await this.apis.privateOrder_sharedAccount({ orderId, account });
        if (!res || res.code !== 0) return;
        this.$message.success('关联成功，课时由双方共同使用');
        const info = await this.apis.privateOrder_info({ id: orderId });
        if (this.detail && this.detail.id === orderId) { this.detail = info.entity; this.sharedAccountInput = ''; }
      } catch (e) { this.$message.error((e && e.message) || '关联失败'); }
      finally { this.sharedAccountLoading = false; }
    },
    async removeSharedAccount(row) {
      if (!this.detail || !row) return;
      try {
        await this.$confirm('确认删除该共享账号关联？不会删除会员账号和订单。', '提示', { type: 'warning' });
        await this.apis.privateOrder_removeSharedAccount({ orderId: this.detail.id, memberId: row.memberId });
        const info = await this.apis.privateOrder_info({ id: this.detail.id });
        this.detail = info.entity;
        this.$message.success('关联已删除');
      } catch (e) {
        if (e !== 'cancel' && e !== 'close') this.$message.error((e && e.message) || '删除关联失败');
      }
    },
    async openDetail(row) {
      this.sharedAccountInput = '';
      this.paymentDetail = row;
      this.detail = null;
      this.detailVisible = true;
      var res = await this.apis.privateOrder_info({ id: row.id });
      this.detail = (res && res.entity) || null;
    },
    openRefund(row) {
      this.refundRow = row;
      this.refundForm = { refundAmount: '', remark: '' };
      this.refundVisible = true;
    },
    async setClientVisibility(row, clientHidden) {
      try {
        await this.$confirm(clientHidden === 1
          ? '隐藏后，会员端订单列表和订单详情不再显示该订单；后台记录、权益和账务保留。'
          : '恢复后，会员可再次查看该订单。', clientHidden === 1 ? '隐藏订单' : '恢复显示', {
          confirmButtonText: '确认', cancelButtonText: '取消'
        });
      } catch (action) {
        return;
      }
      this.visibilityUpdatingId = row.id;
      try {
        var res = await this.apis.privateOrder_clientVisibility({ orderId: row.id, clientHidden });
        if (res && res.code === 0) {
          this.$message.success(clientHidden === 1 ? '已在客户端隐藏' : '已恢复显示');
          await this.getData();
        }
      } catch (error) {
        // 接口错误由公共拦截器展示，按钮状态在 finally 恢复。
      } finally {
        this.visibilityUpdatingId = null;
      }
    },
    deleteOrder() {
      this.$message.warning('购买记录不允许删除，请使用隐藏功能');
    },
    submitRefund() {
      var amountText = String(this.refundForm.refundAmount || '').trim();
      var amt = Number(amountText);
      if (!/^\d+(\.\d{1,2})?$/.test(amountText) || isNaN(amt) || amt <= 0) {
        this.$message.warning('请输入正确的退款登记金额，最多两位小数');
        return;
      }
      if (amt > this.refundableAmount) {
        this.$message.warning('退款登记金额不可超过 ' + this.money(this.refundableAmount));
        return;
      }
      var data = {
        orderId: this.refundRow.id,
        refundAmount: amountText,
        remark: this.refundForm.remark
      };
      this.$confirm('登记后会终结订单结算、关闭剩余权益及未上预约，并结清已上课程。支付渠道资金需人工退回。确认登记退费吗？', '确认退款登记', {
        confirmButtonText: '确认登记',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(() => {
        this.refundLoading = true;
        return this.apis.privateOrder_refund(data);
      }).then((res) => {
        if (res && res.code === 0) {
          this.$message.success('退款登记已保存');
          this.refundVisible = false;
          this.getData();
        }
      }).catch(() => { /* 用户取消或接口失败均不重复提示 */ }).then(() => {
        this.refundLoading = false;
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
.stat-card {
  text-align: center;
  .stat-label { font-size: 13px; color: #909399; }
  .stat-value { font-size: 26px; font-weight: 700; margin: 8px 0 2px; }
  .stat-unit { font-size: 12px; color: #c0c4cc; }
}
.detail-wrap { padding: 0 20px 20px; }
.detail-section-title { font-weight: bold; color: #303133; margin: 18px 0 10px; padding-left: 8px; border-left: 3px solid #409EFF; }
.detail-row { line-height: 32px; color: #606266; }
.detail-row .lab { display: inline-block; color: #909399; margin-right: 8px; min-width: 66px; }
.detail-empty { color: #909399; padding: 6px 8px; }
.text-danger { color: #F56C6C; }
.refund-tip { background: #f5f7fa; padding: 10px 14px; border-radius: 4px; margin-bottom: 14px; line-height: 24px; font-size: 13px; }
.refund-tip p { margin: 0; }
.refund-alert { margin-bottom: 12px; }
.create-alert { margin-bottom: 18px; }
</style>
