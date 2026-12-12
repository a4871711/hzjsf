<template>
  <div>
    <!-- 顶部标题 + 副标题 -->
    <div class="page-head">
      <div class="page-title">私教商品</div>
      <div class="page-desc">维护私教商品主数据：基础信息、价格权益、课时有效期、预约规则、适用门店/教练、分期与附赠团课配置，支持上架/下架、复制。上架前需通过后端上架校验（门店、可约教练、售价、课时等）。</div>
    </div>

    <!-- 商品状态统计：由后端按当前筛选条件和门店权限汇总，不受分页影响。 -->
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
      :isSelection="true"
      :isHandle="true"
      :isPagination="true"
      :tableData="tableData"
      :tableCols="tableCols"
      :tablePage="pagination"
      :loading="tableLoading"
      :tableHandles="tableHandles"
      @select="handleSelect"
      @refresh="page()"
      ref="rtable" />

    <!-- 商品新增/编辑：自定义大宽度抽屉（7 组表单，配置驱动不够，用分组 el-form）-->
    <el-drawer
      :title="drawerTitle"
      :visible.sync="drawerVisible"
      size="820px"
      :destroy-on-close="true"
      :wrapperClosable="false">
      <div class="drawer-body" v-loading="drawerLoading">
        <el-form :model="form" :rules="formRules" ref="productForm" label-width="130px" size="small">

          <!-- ① 基础信息 -->
          <div class="group-title">基础信息</div>
          <el-row :gutter="16" class="basic-info-row">
            <el-col :span="12">
              <el-form-item label="商品名称" prop="productName">
                <el-input v-model="form.productName" placeholder="2-30 个字符" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="副标题" prop="productSubtitle">
                <el-input v-model="form.productSubtitle" placeholder="选填，0-50 字" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="商品类型" prop="productTypeId">
                <el-select v-model="form.productTypeId" @change="onProductTypeChange" placeholder="请选择商品类型" filterable style="width:100%;">
                  <el-option v-for="op in typeOptions" :key="op.value" :label="op.label" :value="op.value" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="服务类型" prop="serviceType">
                <el-radio-group v-model="form.serviceType" @change="onServiceTypeChange">
                  <el-radio :label="1">一对一</el-radio>
                  <el-radio :label="2">一对多</el-radio>
                </el-radio-group>
                <div class="tip service-type-tip" v-if="form.serviceType === 1">一对一：单时段可预约人数锁定为 1</div>
                <div class="multi-capacity-box" v-else>
                  <span>一对</span>
                  <el-input-number
                    v-model="form.bookingCapacity"
                    :min="2"
                    :max="99"
                    :step="1"
                    :precision="0"
                    controls-position="right"
                    size="small"
                    class="multi-capacity-input" />
                  <span class="tip service-type-tip">填大于 1 的整数（如 2、3、4）</span>
                </div>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="商品分类" prop="categoryId">
                <el-select v-model="form.categoryId" placeholder="请选择商品分类" clearable filterable style="width:100%;">
                  <el-option v-for="op in categoryOptions" :key="op.value" :label="op.label" :value="op.value" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="封面图" prop="coverUrl">
                <el-upload
                  class="cover-uploader"
                  :action="uploadUrl"
                  :show-file-list="false"
                  :on-success="onCoverSuccess"
                  :before-upload="beforeCoverUpload"
                  name="file">
                  <img v-if="form.coverUrl" :src="form.coverUrl | formatImg" class="cover-img" />
                  <i v-else class="el-icon-plus cover-uploader-icon"></i>
                </el-upload>
              </el-form-item>
            </el-col>
            <el-col :span="24">
              <el-form-item label="商品简介" prop="productIntro">
                <el-input type="textarea" :rows="2" v-model="form.productIntro" placeholder="选填，填写则需 20-200 字" />
              </el-form-item>
            </el-col>
            <el-col :span="24">
              <el-form-item label="训练目标" prop="targetDesc">
                <el-input type="textarea" :rows="2" v-model="form.targetDesc" placeholder="选填，训练目标说明" />
              </el-form-item>
            </el-col>
            <el-col :span="24">
              <el-form-item label="商品详情" prop="productDetail">
                <!-- 富文本：复用全局 r-tinymce 组件 -->
                <r-tinymce v-model="form.productDetail" :height="260" :width="640"></r-tinymce>
              </el-form-item>
            </el-col>
          </el-row>

          <!-- ② 价格与库存 -->
          <div class="group-title">价格与库存</div>
          <el-row :gutter="16">
            <el-col :span="12">
              <el-form-item label="原价（划线价）" prop="originalPrice">
                <el-input v-model="form.originalPrice" placeholder="选填，展示用划线价">
                  <template slot="prepend">¥</template>
                </el-input>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="售价" prop="salePrice">
                <el-input v-model="form.salePrice" placeholder="必填，≥0">
                  <template slot="prepend">¥</template>
                </el-input>
              </el-form-item>
            </el-col>
            <el-col :span="24">
              <el-form-item label="权益价">
                <div class="benefit-price-list">
                  <div class="benefit-price-row" v-for="(item, index) in form.benefitPrices" :key="item.rowKey">
                    <el-select v-model="item.vipCardId" filterable placeholder="选择 VIP 权益卡" class="benefit-card-select">
                      <el-option
                        v-for="op in availableBenefitCardOptions(item.vipCardId)"
                        :key="op.value"
                        :label="op.label"
                        :value="op.value" />
                    </el-select>
                    <el-input v-model="item.benefitPrice" placeholder="对应权益价" class="benefit-price-input">
                      <template slot="prepend">¥</template>
                    </el-input>
                    <el-button type="text" class="benefit-price-delete" @click="removeBenefitPrice(index)">删除</el-button>
                  </div>
                  <el-button size="mini" type="primary" plain icon="el-icon-plus" @click="addBenefitPrice">添加权益价</el-button>
                  <span class="tip">可绑定多个 VIP 权益卡；会员同时命中多张时，自动取最低权益价</span>
                </div>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="新人价" prop="newUserPrice">
                <el-input v-model="form.newUserPrice" placeholder="选填">
                  <template slot="prepend">¥</template>
                </el-input>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="是否限购">
                <el-radio-group v-model="form.purchaseLimitEnabled"><el-radio :label="0">否</el-radio><el-radio :label="1">是</el-radio></el-radio-group>
              </el-form-item>
              <template v-if="form.purchaseLimitEnabled === 1">
                <el-form-item label="每人最多购买次数"><el-input v-model="form.purchaseLimit" placeholder="正整数；留空不限制累计次数" /></el-form-item>
                <el-form-item label="每月最多购买次数"><el-input v-model="form.monthlyPurchaseLimit" placeholder="正整数；按自然月计算" /></el-form-item>
              </template>
            </el-col>
            <el-col :span="12">
              <el-form-item label="可售库存" prop="saleStock">
                <el-input v-model="form.saleStock" placeholder="留空=不限量" />
              </el-form-item>
            </el-col>
          </el-row>

          <!-- ③ 课时与有效期 -->
          <div class="group-title">课时与有效期</div>
          <el-row :gutter="16">
            <el-col :span="24">
              <el-form-item label="结算方式">
                <el-radio-group v-model="form.settlementMode" @change="onSettlementModeChange">
                  <el-radio :label="1" :disabled="expectedSettlementMode(form.productTypeId) !== 1">按节结算</el-radio>
                  <el-radio :label="2" :disabled="expectedSettlementMode(form.productTypeId) !== 2">包月/包多月按周期结算</el-radio>
                  <el-radio :label="3" :disabled="expectedSettlementMode(form.productTypeId) !== 3">特殊节次套餐按阶梯周期结算</el-radio>
                </el-radio-group>
                <div class="tip">按节结算：按未结算总金额÷剩余课时×（课程分成比例＋实际授课教练等级比例）动态闭环；按周期：按该周期实际上课量计算；特殊节次套餐（含体验服务与特殊节次套餐）：按教练配置的阶梯周期单节固定金额结算。</div>
              </el-form-item>
            </el-col>
            <el-col :span="24" v-if="Number(form.settlementMode) === 2">
              <el-form-item label="课次限制">
                <el-radio-group v-model="form.lessonLimitType"><el-radio :label="1">限制总课次</el-radio><el-radio :label="2">有效期内不限总课次</el-radio></el-radio-group>
                <div class="tip">不限总课次仍遵守预约频次限制；课时显示开关只控制展示。</div>
              </el-form-item>
            </el-col>
            <el-col :span="12" v-if="Number(form.lessonLimitType) !== 2">
              <el-form-item label="课时数量" prop="lessonCount">
                <div class="lesson-count-setting">
                  <el-input v-model="form.lessonCount" placeholder="必填，>0" />
                  <el-switch
                    v-model="form.lessonCountVisible"
                    :active-value="1"
                    :inactive-value="0"
                    title="控制微信小程序和手机端商品详情是否显示课时数量" />
                  <span class="lesson-count-visible-text">{{ form.lessonCountVisible === 1 ? '显示' : '不显示' }}</span>
                </div>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="单节时长(分钟)" prop="durationMinutes">
                <!-- duration_minutes 单字段唯一可编辑处；预约规则区只读联动展示 -->
                <el-input v-model="form.durationMinutes" placeholder="默认 60" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="有效期" prop="validityLong">
                <el-radio-group v-model="form.validityLong" @change="onValidityLongChange">
                  <el-radio :label="0">按天数</el-radio>
                  <el-radio :label="1">长期有效</el-radio>
                </el-radio-group>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="有效期天数" prop="validityDays" v-if="form.validityLong === 0">
                <el-input v-model="form.validityDays" placeholder="天数，>0" />
              </el-form-item>
            </el-col>
            <el-col :span="24" v-if="Number(form.settlementMode) === 2">
              <el-form-item label="结算周期">
                <el-radio-group v-model="form.customSettlementCycles"><el-radio :label="0">单周期（整个有效期）</el-radio><el-radio :label="1">自定义多周期</el-radio></el-radio-group>
                <div v-if="!form.customSettlementCycles" class="tip">整个有效期为一期，按实际授课教练匹配包月课时分成规则。</div>
              </el-form-item>
              <div v-if="form.customSettlementCycles" style="margin:0 12px 18px">
                <el-table :data="form.settlementCycles" border size="mini">
                  <el-table-column label="期次" width="50"><template slot-scope="scope">{{ scope.$index + 1 }}</template></el-table-column>
                  <el-table-column label="天数" min-width="76"><template slot-scope="scope"><el-input v-model="scope.row.days" /></template></el-table-column>
                  <el-table-column label="实付占比%" min-width="90"><template slot-scope="scope"><el-input v-model="scope.row.amountPercent" /></template></el-table-column>
                  <el-table-column width="55"><template slot-scope="scope"><el-button type="text" @click="form.settlementCycles.splice(scope.$index, 1)">删除</el-button></template></el-table-column>
                </el-table>
                <el-button size="mini" plain type="primary" style="margin-top:10px" @click="addSettlementCycle">增加周期</el-button>
                <div class="tip">各期天数合计须等于商品有效期，实付占比合计为 100%。最后一期承接有效期调整；各期分成按实际授课教练的包月课时规则计算。保存商品不改写已购买订单的结算快照。</div>
              </div>
            </el-col>
            <el-col :span="12">
              <el-form-item label="是否支持退款" prop="refundType">
                <el-radio-group v-model="form.refundType">
                  <el-radio :label="1">支持</el-radio>
                  <el-radio :label="2">不支持</el-radio>
                  <el-radio :label="3">人工审核</el-radio>
                </el-radio-group>
              </el-form-item>
            </el-col>
            <el-col :span="24" v-if="form.refundType === 1">
              <el-form-item label="退款规则" prop="refundRule">
                <el-input type="textarea" :rows="2" v-model="form.refundRule" placeholder="支持退款时必填，说明退款条件" />
              </el-form-item>
            </el-col>
          </el-row>

          <!-- ④ 预约规则 -->
          <div class="group-title">预约规则</div>
          <el-row :gutter="16">
            <el-col :span="12">
              <el-form-item label="单次服务时长">
                <!-- 与「单节时长」同一字段(duration_minutes)，此处只读联动，避免双写 -->
                <el-input :value="form.durationMinutes" disabled placeholder="同「单节时长」">
                  <template slot="append">分钟</template>
                </el-input>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="预约间隔(分钟)" prop="bookingGapMinutes">
                <el-input v-model="form.bookingGapMinutes" placeholder="默认 0" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="单时段可约人数" prop="bookingCapacity">
                <el-input :value="form.serviceType === 1 ? 1 : form.bookingCapacity" disabled placeholder="随服务类型联动">
                  <template slot="append">人</template>
                </el-input>
              </el-form-item>
            </el-col>
            <el-col :span="24">
              <el-form-item label="上课频次限制">
                <div class="lesson-limit-setting">
                  <div class="lesson-limit-group">
                    <span>每</span>
                    <el-input v-model="form.lessonLimitPeriodDays" placeholder="1" />
                    <span>天最多上</span>
                    <el-input v-model="form.dailyLessonLimit" placeholder="1" />
                    <span>节</span>
                  </div>
                  <div class="lesson-limit-group">
                    <span>每天最多上</span>
                    <el-input v-model="form.maxLessonsPerDay" placeholder="1" />
                    <span>节</span>
                  </div>
                </div>
                <span class="tip">从每份权益生效日起按固定周期计算，已取消预约不占额度</span>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="最晚可预约(小时)" prop="latestBookingHours">
                <el-input v-model="form.latestBookingHours" placeholder="默认 2" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="最晚无责取消(小时)" prop="latestFreeCancelHours">
                <el-input v-model="form.latestFreeCancelHours" placeholder="默认 2" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="爽约是否扣课" prop="noShowDeduct">
                <el-radio-group v-model="form.noShowDeduct">
                  <el-radio :label="1">扣课</el-radio>
                  <el-radio :label="0">不扣</el-radio>
                </el-radio-group>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="预约需教练确认">
                <el-switch v-model="form.coachConfirmRequired" :active-value="1" :inactive-value="0" />
              </el-form-item>
            </el-col>
          </el-row>

          <!-- ⑤ 适用门店 / 可选的销售人 / 可见人群 -->
          <div class="group-title">适用范围</div>
          <el-row :gutter="16">
            <el-col :span="24">
              <el-form-item label="适用门店" prop="storeIds">
                <el-select v-model="form.storeIds" multiple filterable placeholder="必选至少一个门店" style="width:100%;">
                  <el-option v-for="op in storeOptions" :key="op.value" :label="op.label" :value="op.value" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="24">
              <el-form-item label="可选的销售人">
                <el-select v-model="form.coachIds" multiple filterable placeholder="请选择可选的销售人，可多选" style="width:100%;">
                  <el-option v-for="op in coachOptions" :key="op.value" :label="op.label" :value="op.value" />
                </el-select>
                <span class="tip">销售提成在商品仅配置一名销售人时自动归属；课时费按实际授课教练结算。</span>
              </el-form-item>
            </el-col>
            <el-col :span="24">
              <el-form-item label="可见人群">
                <el-checkbox-group v-model="form.visibleGroupsArr">
                  <el-checkbox label="member">会员</el-checkbox>
                  <el-checkbox label="new_user">新用户</el-checkbox>
                  <el-checkbox label="student">学生</el-checkbox>
                </el-checkbox-group>
                <span class="tip">不选=全部可见</span>
              </el-form-item>
            </el-col>
          </el-row>

          <!-- ⑥ 分期与支付设置 -->
          <div class="group-title">分期与支付设置</div>
          <el-row :gutter="16">
            <el-col :span="12">
              <el-form-item label="是否支持分期">
                <el-switch v-model="form.installmentEnabled" :active-value="1" :inactive-value="0"
                           @change="onInstallmentEnabledChange" />
              </el-form-item>
            </el-col>
            <template v-if="form.installmentEnabled === 1">
              <el-col :span="24">
                <el-form-item label="分期方案">
                  <div class="installment-period-list">
                    <div v-for="(period, index) in form.installmentPeriods" :key="index" class="installment-period-row">
                      <span class="installment-period-name">第{{ index + 1 }}期</span>
                      <el-input v-model="period.durationDays" class="installment-days-input" placeholder="有效天数">
                        <template slot="append">天</template>
                      </el-input>
                      <el-input v-model="period.amount" class="installment-amount-input" placeholder="本期金额">
                        <template slot="prepend">¥</template>
                      </el-input>
                      <el-button v-if="form.installmentPeriods.length > 2" type="text" class="installment-delete"
                                 @click="removeInstallmentPeriod(index)">删除</el-button>
                    </div>
                    <div class="installment-period-actions">
                      <el-button type="primary" plain size="small" icon="el-icon-plus" @click="addInstallmentPeriod">增加一期</el-button>
                      <span>共 {{ form.installmentPeriods.length }} 期，金额合计：<b>¥{{ installmentTotalAmount }}</b></span>
                    </div>
                    <div class="installment-tip">每期由用户主动支付；支付成功后，课程权益增加该期配置的有效天数。</div>
                  </div>
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="到期未续费">
                  <span>暂停预约，支付下一期后恢复</span>
                </el-form-item>
              </el-col>
            </template>
          </el-row>

          <!-- ⑦ 附赠团课权益 + 上下架设置 -->
          <div class="group-title">附赠团课权益</div>
          <el-row :gutter="16">
            <el-col :span="12">
              <el-form-item label="是否赠送团课">
                <el-switch v-model="form.groupBenefitEnabled" :active-value="1" :inactive-value="0" />
              </el-form-item>
            </el-col>
            <template v-if="form.groupBenefitEnabled === 1">
              <el-col :span="12">
                <el-form-item label="赠送团课次数" prop="groupBenefitGiftCount">
                  <el-input v-model="form.groupBenefitGiftCount" placeholder=">0" />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="权益有效期(天)" prop="groupBenefitValidityDays">
                  <el-input v-model="form.groupBenefitValidityDays" placeholder=">0" />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="适用团课范围">
                  <el-radio-group v-model="form.groupBenefitScopeType">
                    <el-radio :label="1">全部团课</el-radio>
                    <el-radio :label="2">指定团课商品</el-radio>
                  </el-radio-group>
                </el-form-item>
              </el-col>
              <el-col :span="24" v-if="form.groupBenefitScopeType === 2">
                <el-form-item label="指定团课商品" prop="groupProductIds">
                  <el-select v-model="form.groupProductIds" multiple filterable placeholder="范围=指定时必选" style="width:100%;">
                    <el-option v-for="op in availableGroupProductOptions" :key="op.value" :label="op.label" :value="op.value" />
                  </el-select>
                </el-form-item>
              </el-col>
            </template>
          </el-row>

          <div class="group-title">上下架设置</div>
          <el-row :gutter="16">
            <el-col :span="12">
              <el-form-item label="上架状态" prop="listingStatus">
                <el-radio-group v-model="form.listingStatus">
                  <el-radio :label="1">已上架</el-radio>
                  <el-radio :label="0">未上架</el-radio>
                </el-radio-group>
                <span class="tip" v-if="form.listingStatus === 1">保存时将执行上架校验</span>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="排序权重" prop="sortNo">
                <el-input v-model="form.sortNo" placeholder="越大越靠前" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="定时上架时间">
                <el-date-picker v-model="form.listingAt" type="datetime" value-format="yyyy-MM-dd HH:mm:ss" placeholder="选填，到点自动上架" style="width:100%;" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="定时下架时间">
                <el-date-picker v-model="form.unlistingAt" type="datetime" value-format="yyyy-MM-dd HH:mm:ss" placeholder="选填，到点自动下架" style="width:100%;" />
              </el-form-item>
            </el-col>
          </el-row>
        </el-form>

        <div class="drawer-footer">
          <el-button @click="drawerVisible = false">取消</el-button>
          <el-button type="primary" :loading="submitLoading" @click="submitForm">保存</el-button>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script>
export default {
  components: {},
  data () {
    return {
      tableLoading: false,
      exporting: false,
      selection: [],
      // 下拉数据源
      typeOptions: [],
      categoryOptions: [],
      storeOptions: [],
      coachOptions: [],
      groupClassOptions: [],
      benefitCardOptions: [],
      benefitPriceRowSeq: 0,
      // id -> name 映射（列表展示用）
      typeMap: {},
      searchData: {
        productName: '',
        productTypeId: '',
        serviceType: '',
        storeId: '',
        coachId: '',
        minPrice: '',
        maxPrice: '',
        listingStatus: '',
        createTime: []
      },
      searchForm: [
        { type: 'input', placeholder: '商品名称', prop: 'productName', width: 160 },
        { type: 'select', placeholder: '商品类型', prop: 'productTypeId', width: 150, options: [] },
        { type: 'select',
          placeholder: '服务类型',
          prop: 'serviceType',
          width: 130,
          options: [
          { value: 1, label: '一对一' },
          { value: 2, label: '一对多' }
          ] },
        { type: 'select', placeholder: '适用门店', prop: 'storeId', width: 160, options: [] },
        { type: 'select', placeholder: '可选的销售人', prop: 'coachId', width: 150, options: [] },
        { type: 'input', placeholder: '最低价', prop: 'minPrice', width: 110 },
        { type: 'input', placeholder: '最高价', prop: 'maxPrice', width: 110 },
        { type: 'select',
          placeholder: '上架状态',
          prop: 'listingStatus',
          width: 130,
          options: [
          { value: 1, label: '已上架' },
          { value: 0, label: '未上架' }
          ] },
        { type: 'daterange', placeholder: '创建时间', prop: 'createTime', width: 240, value_format: 'yyyy-MM-dd' }
      ],
      searchHandle: [
        { label: '搜索', type: 'primary', handle: e => this.getData() },
        { label: '重置', handle: e => this.reset() }
      ],
      tableHandles: [
        { label: '新增商品', type: 'primary', icon: 'el-icon-plus', isShow: () => this.checkBtn('sys:ptproduct:save'), handle: e => this.openAdd() },
        { label: '批量删除', type: 'danger', icon: 'el-icon-delete', isShow: () => this.checkBtn('sys:ptproduct:delete'), handle: e => this.delBatch() },
        { label: '导出', icon: 'el-icon-download', handle: e => this.exportData() }
      ],
      tableData: [],
      productStats: {
        productCount: 0,
        listedCount: 0,
        unlistedCount: 0,
        soldOutCount: 0
      },
      tableCols: [
        { label: '编号', prop: 'productNo', width: 140 },
        { label: '封面', type: 'image', prop: 'coverUrl', width: 80 },
        { label: '商品名称', type: 'html', width: 180, html: (row) => this.nameHtml(row) },
        { label: '类型', type: 'tag', width: 90, prop: 'typeName', theme: () => 'primary', formatter: e => e.typeName || '-' },
        { label: '服务类型', type: 'tag', width: 100, prop: 'serviceType', theme: (row) => row.serviceType === 1 ? 'info' : 'warning', formatter: e => e.serviceType === 1 ? '一对一' : ('一对' + (Number(e.bookingCapacity) > 1 ? Number(e.bookingCapacity) : '多')) },
        // 列表暂保持精简展示；后端聚合名称用于导出，完整配置仍在编辑详情中查看。
        { label: '适用门店', width: 90, formatter: () => '详情查看' },
        { label: '可选的销售人', width: 90, formatter: () => '详情查看' },
        { label: '价格', type: 'html', width: 130, html: (row) => this.priceHtml(row) },
        { label: '课时', prop: 'lessonCount', width: 90, formatter: row => Number(row.lessonLimitType) === 2 ? '不限总课次' : row.lessonCount },
        { label: '结算方式', prop: 'settlementMode', width: 120, formatter: row => Number(row.settlementMode) === 2 ? '按周期' : (Number(row.settlementMode) === 3 ? '特殊节次阶梯' : '按节') },
        { label: '单次时长', prop: 'durationMinutes', width: 90, formatter: e => (e.durationMinutes || 0) + '分钟' },
        { label: '有效期', prop: 'validityDays', width: 90, formatter: e => e.validityDays === -1 ? '长期' : ((e.validityDays || 0) + '天') },
        { label: '上架状态', type: 'switch', prop: 'listingStatus', width: 100, values: [1, 0], change: (row) => this.changeListing(row), isDisabled: () => !this.checkBtn('sys:ptproduct:update') },
        { label: '排序', prop: 'sortNo', width: 70 },
        { label: '创建时间', prop: 'createdAt', width: 160, formatter: e => this.parseTime(e.createdAt) },
        { label: '更新时间', prop: 'updatedAt', width: 160, formatter: e => this.parseTime(e.updatedAt) },
        {
          label: '操作',
          type: 'button',
          width: 220,
          fixed: 'right',
          btnList: [
            { label: '编辑', type: 'success', size: 'mini', icon: 'el-icon-edit', isShow: () => this.checkBtn('sys:ptproduct:update'), handle: (row) => this.openEdit(row) },
            { label: '复制', type: 'primary', size: 'mini', icon: 'el-icon-document-copy', isShow: () => this.checkBtn('sys:ptproduct:save'), handle: (row) => this.copyProduct(row) },
            { label: '删除', type: 'danger', size: 'mini', icon: 'el-icon-delete', isShow: () => this.checkBtn('sys:ptproduct:delete'), handle: (row) => this.del(row) }
          ]
        }
      ],
      pagination: { limit: 10, offset: 1, total: 0 },
      // ===== 抽屉表单 =====
      drawerVisible: false,
      drawerLoading: false,
      submitLoading: false,
      drawerTitle: '新增商品',
      uploadUrl: (process.env.NODE_ENV !== 'production' ? 'proxyApi/' : process.env.VUE_APP_URL) + '/sys/uploads',
      form: this.blankForm(),
      formRules: {
        productName: [
          { required: true, message: '请输入商品名称', trigger: 'blur' },
          { min: 2, max: 30, message: '商品名称长度 2-30 个字符', trigger: 'blur' }
        ],
        productTypeId: [
          { required: true, message: '请选择商品类型', trigger: 'change' }
        ],
        serviceType: [
          { required: true, message: '请选择服务类型', trigger: 'change' }
        ],
        salePrice: [
          { required: true, message: '请输入售价', trigger: 'blur' }
        ],
        lessonCount: [
          { required: true, message: '请输入课时数量', trigger: 'blur' }
        ],
        durationMinutes: [
          { required: true, message: '请输入单节时长', trigger: 'blur' }
        ],
        dailyLessonLimit: [
          { required: true, message: '请输入周期预约上限', trigger: 'blur' }
        ],
        maxLessonsPerDay: [
          { required: true, message: '请输入每日预约上限', trigger: 'blur' }
        ],
        lessonLimitPeriodDays: [
          { required: true, message: '请输入预约周期天数', trigger: 'blur' }
        ],
        storeIds: [
          { required: true, type: 'array', min: 1, message: '请至少选择一个适用门店', trigger: 'change' }
        ]
      }
    }
  },
  computed: {
    statCards () {
      var stats = this.productStats || {}
      return [
        { label: '商品总数（筛选结果）', value: Number(stats.productCount) || 0, unit: '个', color: '#409eff' },
        { label: '已上架数', value: Number(stats.listedCount) || 0, unit: '个', color: '#67c23a' },
        { label: '未上架数', value: Number(stats.unlistedCount) || 0, unit: '个', color: '#909399' },
        { label: '已售罄数', value: Number(stats.soldOutCount) || 0, unit: '个', color: '#f56c6c' }
      ]
    },
    availableGroupProductOptions () {
      var currentId = Number(this.form.id)
      return this.groupClassOptions.filter(function (item) {
        return !currentId || Number(item.value) !== currentId
      })
    },
    installmentTotalAmount () {
      var total = (this.form.installmentPeriods || []).reduce(function (sum, item) {
        var amount = Number(item.amount)
        return sum + (isFinite(amount) ? amount : 0)
      }, 0)
      return total.toFixed(2)
    }
  },
  mounted () {
    this.getData()
    this.getTypeOptions()
    this.getCategoryOptions()
    this.getStoreList()
    this.getCoachList()
    this.getGroupClassList()
    this.getBenefitCardOptions()
  },
  activated () {
    // 从分类管理页切回商品页时刷新下拉，无需整页刷新。
    this.getCategoryOptions()
  },
  methods: {
    expectedSettlementMode (productTypeId) {
      var id = Number(productTypeId)
      if (id === 3) return 2
      if (id === 1 || id === 7) return 3
      return 1
    },
    onProductTypeChange () {
      this.form.settlementMode = this.expectedSettlementMode(this.form.productTypeId)
      this.onSettlementModeChange()
    },
    onSettlementModeChange () {
      if (Number(this.form.settlementMode) !== 2) this.form.lessonLimitType = 1
      if (Number(this.form.settlementMode) === 2) this.form.validityLong = 0
    },
    addSettlementCycle () {
      this.form.settlementCycles.push({ days: 30, amountPercent: '' })
    },
    validateSettlement () {
      const f = this.form
      if (Number(f.settlementMode) !== this.expectedSettlementMode(f.productTypeId)) {
        this.$message.warning('商品类型与结算方式不一致：包月服务须按周期结算，体验服务和特殊节次套餐须按特殊节次阶梯周期结算，其他课程须按节结算')
        return false
      }
      if (Number(f.settlementMode) !== 2) return true
      if (f.validityLong === 1 || !Number.isInteger(Number(f.validityDays)) || Number(f.validityDays) < 1) {
        this.$message.warning('按周期结算须设置明确的有效期天数')
        return false
      }
      if (!f.customSettlementCycles) return true
      const cycles = f.settlementCycles || []
      if (cycles.length < 2) {
        this.$message.warning('自定义多周期至少配置两期')
        return false
      }
      for (let i = 0; i < cycles.length; i++) {
        const item = cycles[i]
        if (!Number.isInteger(Number(item.days)) || Number(item.days) < 1 ||
          !/^\d+(\.\d{1,2})?$/.test(String(item.amountPercent)) || Number(item.amountPercent) <= 0 || Number(item.amountPercent) > 100) {
          this.$message.warning('第 ' + (i + 1) + ' 期配置无效：天数须为正整数，实付占比须在 0-100% 内')
          return false
        }
      }
      const days = cycles.reduce((sum, item) => sum + Number(item.days), 0)
      const percent = cycles.reduce((sum, item) => sum + Math.round(Number(item.amountPercent) * 100), 0)
      if (days !== Number(f.validityDays) || percent !== 10000) {
        this.$message.warning('各期天数合计须等于有效期，实付占比合计须为 100%')
        return false
      }
      return true
    },
    // 表单初始值（product_no/sold_count 后端维护，不入表单）
    blankForm () {
      return {
        id: '',
        productName: '',
        productSubtitle: '',
        productTypeId: '',
        serviceType: 1,
        categoryId: '',
        categoryName: '',
        coverUrl: '',
        productIntro: '',
        productDetail: '',
        targetDesc: '',
        originalPrice: '',
        salePrice: '',
        memberPrice: '', // 历史字段保留兼容，新配置使用 benefitPrices
        benefitPrices: [],
        newUserPrice: '',
        lessonCount: '',
        lessonCountVisible: 1,
        lessonLimitType: 1,
        settlementMode: 1,
        settlementCycleConfig: '',
        customSettlementCycles: 0,
        settlementCycles: [],
        durationMinutes: 60,
        validityLong: 0, // 前端辅助：0=按天数 1=长期(-1)
        validityDays: 365,
        refundType: 2,
        refundRule: '',
        visibleGroupsArr: [], // 前端辅助：提交时 join 成 visibleGroups 字符串
        purchaseLimitEnabled: 0,
        monthlyPurchaseLimit: '',
        purchaseLimit: '',
        saleStock: '',
        bookingGapMinutes: 0,
        bookingCapacity: 1,
        lessonLimitPeriodDays: 1,
        dailyLessonLimit: 1,
        maxLessonsPerDay: 1,
        latestBookingHours: 2,
        latestFreeCancelHours: 2,
        noShowDeduct: 1,
        coachConfirmRequired: 0,
        storeIds: [],
        coachIds: [],
        installmentEnabled: 0,
        installmentDownPaymentAmount: '',
        installmentCount: '',
        installmentIntervalMonths: '',
        installmentOverduePauseBooking: 1,
        installmentPeriods: [],
        groupBenefitEnabled: 0,
        groupBenefitGiftCount: '',
        groupBenefitValidityDays: '',
        groupBenefitScopeType: 1,
        groupProductIds: [],
        listingStatus: 0,
        listingAt: '',
        unlistingAt: '',
        sortNo: 0
      }
    },
    // ===== 列表展示辅助 =====
    nameHtml (row) {
      var name = row.productName || '-'
      var sub = row.productSubtitle ? ('<div style="color:#909399;font-size:12px;">' + row.productSubtitle + '</div>') : ''
      var cate = row.categoryName ? ('<div style="color:#c0c4cc;font-size:12px;">' + row.categoryName + '</div>') : ''
      return '<div>' + name + '</div>' + sub + cate
    },
    priceHtml (row) {
      var sale = (row.salePrice === 0 || row.salePrice) ? row.salePrice : '-'
      var html = '<span style="font-weight:600;color:#f56c6c;">¥' + sale + '</span>'
      if (row.originalPrice) {
        html += '<div style="text-decoration:line-through;color:#999;font-size:12px;">¥' + row.originalPrice + '</div>'
      }
      return html
    },
    // ===== 列表 =====
    buildListParams (page, limit) {
      var params = {
        productName: this.searchData.productName,
        productTypeId: this.searchData.productTypeId,
        serviceType: this.searchData.serviceType,
        storeId: this.searchData.storeId,
        coachId: this.searchData.coachId,
        minPrice: this.searchData.minPrice,
        maxPrice: this.searchData.maxPrice,
        listingStatus: this.searchData.listingStatus
      }
      if (page !== undefined) params.page = page
      if (limit !== undefined) params.limit = limit
      var range = this.searchData.createTime || []
      if (range.length === 2) {
        // 后端 mapper 用 beginTime/endTime 过滤 created_at
        params.beginTime = range[0] + ' 00:00:00'
        params.endTime = range[1] + ' 23:59:59'
      }
      return params
    },
    async getData () {
      this.tableLoading = true
      try {
        var params = this.buildListParams(this.pagination.offset, this.pagination.limit)
        var res = await this.apis.ptProduct_list(params)
        var page = res.page || {}
        this.tableData = page.list || []
        this.pagination.total = page.totalCount || 0
        this.productStats = Object.assign({
          productCount: 0,
          listedCount: 0,
          unlistedCount: 0,
          soldOutCount: 0
        }, res.stats || {})
      } finally {
        this.tableLoading = false
      }
    },
    page () {
      this.getData()
    },
    reset () {
      this.searchData = { productName: '', productTypeId: '', serviceType: '', storeId: '', coachId: '', minPrice: '', maxPrice: '', listingStatus: '', createTime: [] }
      this.pagination.offset = 1
      this.getData()
    },
    handleSelect (rows) {
      this.selection = rows || []
    },
    // ===== 下拉数据 =====
    async getTypeOptions () {
      var res = await this.apis.ptProductType_options()
      var list = res.list || []
      var map = {}
      var opts = list.map(function (r) {
        map[r.id] = r.typeName
        return { value: r.id, label: r.typeName }
      })
      this.typeMap = map
      this.typeOptions = opts
      this.searchForm[this.searchIndex(this.searchForm, '商品类型')].options = opts
    },
    async getCategoryOptions () {
      var res = await this.apis.ptProductCategory_options()
      var list = res.list || []
      this.categoryOptions = list.map(function (item) {
        return { value: item.id, label: item.categoryName }
      })
    },
    async getStoreList () {
      var res = await this.apis.store_list({ page: 1, limit: 999 })
      var list = (res.page && res.page.list) || []
      var opts = list.map(function (item) {
        return { value: item.storeAddrId, label: item.storeName }
      })
      this.storeOptions = opts
      this.searchForm[this.searchIndex(this.searchForm, '适用门店')].options = opts
    },
    async getCoachList () {
      var res = await this.apis.ptCoach_list({ page: 1, limit: 999 })
      var list = (res.page && res.page.list) || []
      var opts = list.map(function (item) {
        return { value: item.id, label: item.coachName + (item.mobile ? ('（' + item.mobile + '）') : '') }
      })
      this.coachOptions = opts
      this.searchForm[this.searchIndex(this.searchForm, '可选的销售人')].options = opts
    },
    async getGroupClassList () {
      var res = await this.apis.ptProduct_groupClassOptions()
      var list = res.list || []
      // 指定团课改为关联新私教商品中的一对多商品。
      this.groupClassOptions = list.map(function (item) {
        var statusText = item.listingStatus === 1 ? '已上架' : '未上架'
        return { value: item.id, label: item.productName + '（' + statusText + '）' }
      })
    },
    async getBenefitCardOptions () {
      var res = await this.apis.ptProduct_benefitCardOptions()
      var list = res.list || []
      this.benefitCardOptions = list.map(function (item) {
        var statusText = Number(item.status) === 1 ? '已上架' : '已下架'
        return { value: item.vipCardId, label: item.cardName + '（' + statusText + '）' }
      })
    },
    availableBenefitCardOptions (currentId) {
      var selected = {}
      ;(this.form.benefitPrices || []).forEach(function (item) {
        if (item.vipCardId !== '' && item.vipCardId !== null && item.vipCardId !== undefined) {
          selected[String(item.vipCardId)] = true
        }
      })
      return this.benefitCardOptions.filter(function (item) {
        return String(item.value) === String(currentId) || !selected[String(item.value)]
      })
    },
    addBenefitPrice () {
      this.benefitPriceRowSeq++
      this.form.benefitPrices.push({ rowKey: 'new-' + this.benefitPriceRowSeq, vipCardId: '', benefitPrice: '' })
    },
    removeBenefitPrice (index) {
      this.form.benefitPrices.splice(index, 1)
    },
    // ===== 服务类型 / 有效期联动 =====
    onServiceTypeChange (val) {
      // 一对一：单时段人数锁 1；一对多：默认 2，且必须为大于 1 的整数
      if (val === 1) {
        this.form.bookingCapacity = 1
      } else if (!Number.isInteger(Number(this.form.bookingCapacity)) || Number(this.form.bookingCapacity) <= 1) {
        this.form.bookingCapacity = 2
      }
    },
    onValidityLongChange (val) {
      // 长期：validityDays 提交时置 -1；切回按天数给个默认
      if (val === 1) {
        // 长期不显示天数输入
      } else if (!this.form.validityDays || Number(this.form.validityDays) <= 0) {
        this.form.validityDays = 365
      }
    },
    onInstallmentEnabledChange (enabled) {
      if (enabled === 1 && (!this.form.installmentPeriods || this.form.installmentPeriods.length < 2)) {
        this.form.installmentPeriods = [
          { periodNo: 1, durationDays: 30, amount: '' },
          { periodNo: 2, durationDays: 30, amount: '' }
        ]
      }
    },
    addInstallmentPeriod () {
      this.form.installmentPeriods.push({
        periodNo: this.form.installmentPeriods.length + 1,
        durationDays: 30,
        amount: ''
      })
    },
    removeInstallmentPeriod (index) {
      if (this.form.installmentPeriods.length <= 2) return
      this.form.installmentPeriods.splice(index, 1)
      this.form.installmentPeriods.forEach(function (item, i) {
        item.periodNo = i + 1
      })
    },
    // ===== 封面上传 =====
    beforeCoverUpload (file) {
      var isImg = file.type === 'image/jpeg' || file.type === 'image/png'
      if (!isImg) this.$message.error('封面只能是 JPG/PNG 格式')
      return isImg
    },
    onCoverSuccess (res) {
      if (res && res.code === 0 && res.path && res.path.length) {
        this.form.coverUrl = res.path[0]
      } else {
        this.$message.error((res && res.msg) || '上传失败')
      }
    },
    // ===== 新增 / 编辑 =====
    openAdd () {
      this.form = this.blankForm()
      this.drawerTitle = '新增商品'
      this.drawerVisible = true
      this.clearValidate()
    },
    openEdit (row) {
      this.drawerTitle = '编辑商品'
      this.drawerVisible = true
      this.drawerLoading = true
      this.form = this.blankForm()
      this.apis.ptProduct_info({ id: row.id }).then((res) => {
        if (res && res.code === 0) {
          this.fillForm(res.product || {})
        }
      }).finally(() => {
        this.drawerLoading = false
        this.clearValidate()
      })
    },
    // 把后端 product(扁平实体) 回填到表单
    fillForm (p) {
      var form = this.blankForm()
      Object.keys(form).forEach(function (key) {
        if (p[key] !== undefined && p[key] !== null) form[key] = p[key]
      })
      form.settlementMode = Number(p.settlementMode) || this.expectedSettlementMode(p.productTypeId)
      form.lessonLimitType = Number(p.lessonLimitType) || 1
      if (p.settlementCycleConfig) {
        try {
          const cycles = typeof p.settlementCycleConfig === 'string' ? JSON.parse(p.settlementCycleConfig) : p.settlementCycleConfig
          if (!Array.isArray(cycles)) throw new Error('invalid cycles')
          form.settlementCycles = cycles.map(item => Object.assign({}, item))
          form.customSettlementCycles = cycles.length ? 1 : 0
        } catch (e) {
          this.$message.error('商品结算周期配置格式不正确，请核对后重新配置')
          form.customSettlementCycles = 1
          form.settlementCycles = []
        }
      }
      // 数组类字段
      form.storeIds = Array.isArray(p.storeIds) ? p.storeIds.slice() : []
      form.coachIds = Array.isArray(p.coachIds) ? p.coachIds.slice() : []
      form.groupProductIds = Array.isArray(p.groupProductIds) ? p.groupProductIds.slice() : []
      form.installmentPeriods = Array.isArray(p.installmentPeriods) ? p.installmentPeriods.map(function (item, index) {
        return {
          periodNo: index + 1,
          durationDays: item.durationDays,
          amount: item.amount
        }
      }) : []
      if (form.installmentEnabled === 1 && form.installmentPeriods.length < 2) {
        form.installmentPeriods = [
          { periodNo: 1, durationDays: 30, amount: '' },
          { periodNo: 2, durationDays: 30, amount: '' }
        ]
      }
      var vm = this
      form.benefitPrices = Array.isArray(p.benefitPrices) ? p.benefitPrices.map(function (item) {
        vm.benefitPriceRowSeq++
        return {
          rowKey: item.id ? ('saved-' + item.id) : ('edit-' + vm.benefitPriceRowSeq),
          vipCardId: item.vipCardId,
          benefitPrice: item.benefitPrice
        }
      }) : []
      // 有效期：-1 -> 长期
      if (p.validityDays === -1) {
        form.validityLong = 1
        form.validityDays = 365
      } else {
        form.validityLong = 0
        form.validityDays = (p.validityDays === 0 || p.validityDays) ? p.validityDays : 365
      }
      // 可见人群：数据库字段是 JSON 数组；兼容早期逗号字符串，避免编辑历史数据时丢失选择。
      form.visibleGroupsArr = []
      if (p.visibleGroups) {
        try {
          var visibleGroups = JSON.parse(p.visibleGroups)
          form.visibleGroupsArr = Array.isArray(visibleGroups) ? visibleGroups : []
        } catch (e) {
          form.visibleGroupsArr = String(p.visibleGroups).split(',').filter(function (x) { return x })
        }
      }
      form.id = p.id || ''
      this.form = form
    },
    clearValidate () {
      this.$nextTick(() => {
        if (this.$refs.productForm) this.$refs.productForm.clearValidate()
      })
    },
    // 组装提交 payload（扁平 PtProductEntity）
    buildPayload () {
      var f = this.form
      var data = Object.assign({}, f)
      data.purchaseLimit = f.purchaseLimitEnabled === 1 && f.purchaseLimit !== '' ? Number(f.purchaseLimit) : null
      data.monthlyPurchaseLimit = f.purchaseLimitEnabled === 1 && f.monthlyPurchaseLimit !== '' ? Number(f.monthlyPurchaseLimit) : null
      // 移除前端辅助字段
      delete data.validityLong
      delete data.visibleGroupsArr
      delete data.customSettlementCycles
      delete data.settlementCycles
      data.settlementMode = Number(f.settlementMode)
      data.lessonLimitType = data.settlementMode === 2 ? Number(f.lessonLimitType) : 1
      if (data.lessonLimitType === 2) data.lessonCount = 0
      data.settlementCycleConfig = data.settlementMode === 2 && f.customSettlementCycles ? JSON.stringify(f.settlementCycles.map(item => ({ days: Number(item.days), amountPercent: Number(item.amountPercent) }))) : null
      // 有效期
      data.validityDays = f.validityLong === 1 ? -1 : (f.validityDays === '' ? '' : Number(f.validityDays))
      // visible_groups 是 MySQL JSON 字段，空选项也必须提交合法 JSON 数组 []，不能传空串。
      data.visibleGroups = JSON.stringify(f.visibleGroupsArr || [])
      // 一对一强制单时段 1；一对多传整数人数
      data.bookingCapacity = Number(f.serviceType) === 1 ? 1 : Number(f.bookingCapacity)
      data.lessonLimitPeriodDays = f.lessonLimitPeriodDays === '' ? '' : Number(f.lessonLimitPeriodDays)
      data.dailyLessonLimit = f.dailyLessonLimit === '' ? '' : Number(f.dailyLessonLimit)
      data.maxLessonsPerDay = f.maxLessonsPerDay === '' ? '' : Number(f.maxLessonsPerDay)
      data.memberPrice = null
      data.benefitPrices = (f.benefitPrices || []).map(function (item) {
        return {
          vipCardId: item.vipCardId === '' ? null : Number(item.vipCardId),
          benefitPrice: item.benefitPrice === '' ? null : Number(item.benefitPrice)
        }
      })
      data.installmentPeriods = (f.installmentPeriods || []).map(function (item, index) {
        return {
          periodNo: index + 1,
          durationDays: item.durationDays === '' ? null : Number(item.durationDays),
          amount: item.amount === '' ? null : Number(item.amount)
        }
      })
      if (f.installmentEnabled === 1 && data.installmentPeriods.length) {
        data.installmentDownPaymentAmount = data.installmentPeriods[0].amount
        data.installmentCount = data.installmentPeriods.length
        data.installmentIntervalMonths = 1
        data.installmentOverduePauseBooking = 1
      }
      return data
    },
    submitForm () {
      this.$refs.productForm.validate((valid) => {
        if (!valid) {
          this.$message.warning('请完善必填项')
          return
        }
        if (!this.validateSettlement()) return
        if (this.form.purchaseLimitEnabled === 1) {
          const limits = [this.form.purchaseLimit, this.form.monthlyPurchaseLimit].filter(x => x !== '' && x != null)
          if (!limits.length || limits.some(x => !Number.isInteger(Number(x)) || Number(x) < 1 || Number(x) > 2147483647)) {
            this.$message.warning('请至少填写一种限购次数，且必须是正整数')
            return
          }
        }
        // 前端补充校验：一对多人数及分期/附赠开启时的必填与范围
        var f = this.form
        if (Number(f.serviceType) === 2) {
          var capacity = Number(f.bookingCapacity)
          if (!Number.isInteger(capacity) || capacity <= 1 || capacity > 99) {
            this.$message.error('选择一对多时，人数必须填写大于 1 的整数（如 2、3、4）')
            return
          }
        }
        var benefitCardIds = {}
        for (var benefitIndex = 0; benefitIndex < f.benefitPrices.length; benefitIndex++) {
          var benefitItem = f.benefitPrices[benefitIndex]
          var benefitPrice = Number(benefitItem.benefitPrice)
          if (!benefitItem.vipCardId || benefitItem.benefitPrice === '' || !isFinite(benefitPrice) || benefitPrice < 0) {
            this.$message.error('请完整填写每一条 VIP 权益卡和对应权益价，权益价不能小于0')
            return
          }
          if (benefitPrice > Number(f.salePrice)) {
            this.$message.error('权益价不能高于商品售价')
            return
          }
          if (benefitCardIds[String(benefitItem.vipCardId)]) {
            this.$message.error('同一 VIP 权益卡不能重复配置权益价')
            return
          }
          benefitCardIds[String(benefitItem.vipCardId)] = true
        }
        var lessonLimitPeriodDays = Number(f.lessonLimitPeriodDays)
        if (lessonLimitPeriodDays % 1 !== 0 || lessonLimitPeriodDays < 1 || lessonLimitPeriodDays > 3650) {
          this.$message.error('预约周期天数必须为 1-3650 之间的整数')
          return
        }
        var dailyLessonLimit = Number(f.dailyLessonLimit)
        if (dailyLessonLimit % 1 !== 0 || dailyLessonLimit < 1 || dailyLessonLimit > 99) {
          this.$message.error('周期预约上限必须为 1-99 之间的整数')
          return
        }
        var maxLessonsPerDay = Number(f.maxLessonsPerDay)
        if (maxLessonsPerDay % 1 !== 0 || maxLessonsPerDay < 1 || maxLessonsPerDay > 99) {
          this.$message.error('每日预约上限必须为 1-99 之间的整数')
          return
        }
        if (f.installmentEnabled === 1) {
          var periods = f.installmentPeriods || []
          if (periods.length < 2) {
            this.$message.error('分期已开启：请至少配置2期')
            return
          }
          for (var periodIndex = 0; periodIndex < periods.length; periodIndex++) {
            var days = Number(periods[periodIndex].durationDays)
            var amount = Number(periods[periodIndex].amount)
            if (days % 1 !== 0 || days < 1 || days > 3650) {
              this.$message.error('第' + (periodIndex + 1) + '期有效天数必须是1-3650之间的整数')
              return
            }
            if (!(amount > 0)) {
              this.$message.error('第' + (periodIndex + 1) + '期金额必须大于0')
              return
            }
          }
          if (Math.abs(Number(this.installmentTotalAmount) - Number(f.salePrice)) > 0.001) {
            this.$message.error('各期金额合计必须等于商品售价 ¥' + Number(f.salePrice || 0).toFixed(2))
            return
          }
        }
        if (f.groupBenefitEnabled === 1) {
          if (!(Number(f.groupBenefitGiftCount) > 0) || !(Number(f.groupBenefitValidityDays) > 0)) {
            this.$message.error('附赠团课已开启：赠送次数与有效期需>0')
            return
          }
          if (f.groupBenefitScopeType === 2 && (!f.groupProductIds || !f.groupProductIds.length)) {
            this.$message.error('适用范围为「指定团课商品」时，请至少选择一个团课')
            return
          }
        }
        if (f.refundType === 1 && !f.refundRule) {
          this.$message.error('支持退款时，请填写退款规则')
          return
        }
        this.submit()
      })
    },
    async submit () {
      var data = this.buildPayload()
      this.submitLoading = true
      try {
        var res = !data.id
          ? await this.apis.ptProduct_save(data)
          : await this.apis.ptProduct_update(data)
        if (res && res.code === 0) {
          this.$message.success('操作成功')
          this.drawerVisible = false
          this.getData()
        }
      } catch (e) { /* 失败已由响应拦截器弹错误提示（含上架校验缺项） */ } finally {
        this.submitLoading = false
      }
    },
    // ===== 上架 / 下架（表格开关）=====
    changeListing (row) {
      var toUp = row.listingStatus === 1
      var p = toUp ? this.apis.ptProduct_onCard([row.id]) : this.apis.ptProduct_offCard([row.id])
      p.then((res) => {
        if (res && res.code === 0) {
          this.$message.success(toUp ? '已上架' : '已下架')
          this.getData()
        } else {
          row.listingStatus = toUp ? 0 : 1 // 非成功回滚开关
        }
      }).catch(() => {
        row.listingStatus = toUp ? 0 : 1 // 异常/校验不过回滚（提示已由拦截器弹出）
      })
    },
    // ===== 复制 =====
    copyProduct (row) {
      this.$confirm('确定要复制商品【' + (row.productName || '') + '】吗？复制后为未上架状态。', '提示', {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(() => {
        return this.apis.ptProduct_copy({ id: row.id })
      }).then((res) => {
        if (res && res.code === 0) {
          this.$message.success('复制成功')
          this.getData()
        }
      }).catch(() => {})
    },
    // ===== 删除 =====
    del (row) {
      this.$confirm('确定要删除商品【' + (row.productName || '') + '】吗？已产生订单/预约的商品不可删除。', '提示', {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(() => {
        return this.apis.ptProduct_delete([row.id])
      }).then((res) => {
        if (res && res.code === 0) {
          this.$message.success('删除成功')
          this.getData()
        }
      }).catch(() => {})
    },
    delBatch () {
      if (!this.selection.length) {
        this.$message.warning('请先勾选要删除的商品')
        return
      }
      var ids = this.selection.map(function (r) { return r.id })
      this.$confirm('确定要批量删除选中的 ' + ids.length + ' 个商品吗？', '提示', {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(() => {
        return this.apis.ptProduct_delete(ids)
      }).then((res) => {
        if (res && res.code === 0) {
          this.$message.success('删除成功')
          this.getData()
        }
      }).catch(() => {})
    },
    async exportData () {
      if (this.exporting) {
        this.$message.warning('正在导出，请勿重复操作')
        return
      }
      this.exporting = true
      try {
        var response = await this.apis.ptProduct_export(this.buildListParams())
        var contentType = response.headers['content-type'] || ''
        if (contentType.indexOf('application/json') !== -1) {
          throw new Error('后端未返回 Excel 文件')
        }
        var disposition = response.headers['content-disposition'] || ''
        var fileName = '私教商品列表.xlsx'
        var utf8Match = /filename\*=UTF-8''([^;]+)/i.exec(disposition)
        var legacyMatch = /filename="?([^";]+)"?/i.exec(disposition)
        if (utf8Match) {
          fileName = decodeURIComponent(utf8Match[1])
        } else if (legacyMatch) {
          fileName = legacyMatch[1]
        }
        var blob = new Blob([response.data], {
          type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
        })
        var downloadUrl = window.URL.createObjectURL(blob)
        var link = document.createElement('a')
        link.href = downloadUrl
        link.download = fileName
        document.body.appendChild(link)
        link.click()
        document.body.removeChild(link)
        window.URL.revokeObjectURL(downloadUrl)
        this.$message.success('导出成功')
      } catch (error) {
        this.$message.error('导出失败，请稍后重试')
      } finally {
        this.exporting = false
      }
    }
  }
}
</script>

<style scoped lang="scss">
.page-head {
  margin-bottom: 16px;
}
.page-title {
  font-size: 18px;
  font-weight: 600;
  color: #303133;
}
.page-desc {
  margin-top: 4px;
  font-size: 13px;
  color: #909399;
}
.stat-row {
  margin-bottom: 16px;
}
.stat-card {
  text-align: center;
  .stat-label {
    font-size: 13px;
    color: #909399;
  }
  .stat-value {
    font-size: 26px;
    font-weight: 700;
    margin: 8px 0 2px;
  }
  .stat-unit {
    font-size: 12px;
    color: #c0c4cc;
  }
}
// 抽屉表单
.drawer-body {
  padding: 0 20px 80px;
}
.group-title {
  position: relative;
  padding-left: 10px;
  margin: 18px 0 14px;
  font-size: 15px;
  font-weight: 600;
  color: #303133;
  &::before {
    content: '';
    position: absolute;
    left: 0;
    top: 2px;
    bottom: 2px;
    width: 4px;
    border-radius: 2px;
    background: #409eff;
  }
}
.tip {
  margin-left: 10px;
  font-size: 12px;
  color: #909399;
}
.basic-info-row {
  display: flex;
  flex-wrap: wrap;
}
.service-type-tip {
  margin-left: 0;
  line-height: 20px;
}
.multi-capacity-box {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 6px;
}
.multi-capacity-input {
  width: 110px;
}
.benefit-price-list {
  width: 100%;
}
.benefit-price-row {
  display: flex;
  align-items: center;
  margin-bottom: 10px;
}
.benefit-card-select {
  width: 340px;
  margin-right: 10px;
}
.benefit-price-input {
  width: 220px;
  margin-right: 10px;
}
.benefit-price-delete {
  color: #f56c6c;
}
.installment-period-list {
  width: 100%;
  padding: 14px 16px;
  border: 1px solid #ebeef5;
  border-radius: 6px;
  background: #fafafa;
  box-sizing: border-box;
}
.installment-period-row {
  display: flex;
  align-items: center;
  margin-bottom: 12px;
}
.installment-period-name {
  width: 62px;
  color: #303133;
  font-weight: 600;
}
.installment-days-input {
  width: 220px;
  margin-right: 12px;
}
.installment-amount-input {
  width: 240px;
  margin-right: 12px;
}
.installment-delete {
  color: #f56c6c;
}
.installment-period-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  color: #606266;
  b { color: #f56c6c; }
}
.installment-tip {
  margin-top: 10px;
  color: #909399;
  font-size: 12px;
}
.lesson-count-setting {
  display: flex;
  align-items: center;
  gap: 8px;
  .el-input {
    flex: 1;
    min-width: 0;
  }
}
.lesson-count-visible-text {
  flex: none;
  min-width: 36px;
  color: #606266;
  font-size: 12px;
}
.lesson-limit-setting {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 20px;
  color: #606266;
}
.lesson-limit-group {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  max-width: 100%;
  white-space: nowrap;
  .el-input {
    flex: 0 0 78px;
    width: 78px;
  }
}
.cover-uploader {
  ::v-deep .el-upload {
    border: 1px dashed #d9d9d9;
    border-radius: 6px;
    cursor: pointer;
    width: 100px;
    height: 100px;
    display: flex;
    align-items: center;
    justify-content: center;
    &:hover { border-color: #409eff; }
  }
}
.cover-uploader-icon {
  font-size: 24px;
  color: #8c939d;
}
.cover-img {
  width: 100px;
  height: 100px;
  object-fit: cover;
  display: block;
}
.drawer-footer {
  position: fixed;
  bottom: 0;
  right: 0;
  width: 820px;
  padding: 12px 20px;
  background: #fff;
  border-top: 1px solid #ebeef5;
  text-align: right;
  z-index: 10;
}
</style>
