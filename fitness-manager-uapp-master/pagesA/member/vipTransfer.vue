<template>
	<view class="member-page">
		<!-- 搜索与状态筛选 -->
		<view class="filter-card">
			<view class="search-bar">
				<uv-icon name="search" color="#999999" size="16"></uv-icon>
				<input
					class="search-input"
					type="text"
					v-model="keyword"
					placeholder="搜索转让人/受让人姓名或手机"
					confirm-type="search"
					@confirm="onSearch"
				/>
				<view v-if="keyword" class="clear-btn" @click="clearSearch">
					<uv-icon name="close-circle-fill" color="#CCCCCC" size="16"></uv-icon>
				</view>
				<view class="search-action" @click="onSearch">搜索</view>
			</view>

			<scroll-view scroll-x class="chip-scroll">
				<view class="chip-row">
					<view
						class="chip"
						:class="{ 'chip-active': statusKey === item.value }"
						v-for="item in statusTabs"
						:key="item.value"
						@click="selectStatus(item.value)"
					>
						{{ item.label }}
					</view>
				</view>
			</scroll-view>
		</view>

		<view class="summary-bar">
			<text>{{ storeName }} · 共 {{ totalCount }} 条转让申请</text>
		</view>

		<view v-if="loading && list.length === 0" class="state-box">加载中...</view>
		<view v-else-if="loadError && list.length === 0" class="state-box">
			<view>{{ loadError }}</view>
			<view class="retry-btn" @click="fetchList(true)">重新加载</view>
		</view>
		<view v-else-if="list.length === 0" class="state-box">当前条件下暂无权益转让单</view>

		<view v-else class="card-list">
			<view
				class="transfer-card"
				v-for="item in list"
				:key="item.transferId"
				@click="openDetail(item)"
			>
				<view class="row-top">
					<view class="card-head-left">
						<view class="card-name">{{ item.cardName || 'VIP权益卡' }}</view>
						<view class="card-sub">{{ item.storeName || '-' }} · 单号 #{{ item.transferId }}</view>
					</view>
					<text class="status-pill" :class="getStatusMeta(item.status).cls">
						{{ getStatusMeta(item.status).text }}
					</text>
				</view>

				<!-- 转让人 → 受让人流向条 -->
				<view class="flow-box">
					<view class="flow-side">
						<view class="flow-role">转让人</view>
						<view class="flow-person">{{ item.fromNickname || '-' }}</view>
						<view class="flow-phone">{{ maskPhone(item.fromPhone) }}</view>
					</view>
					<view class="flow-arrow">→</view>
					<view class="flow-side flow-right">
						<view class="flow-role">受让人</view>
						<view class="flow-person">{{ item.toNickname || '-' }}</view>
						<view class="flow-phone">{{ maskPhone(item.toPhone) }}</view>
					</view>
				</view>

				<view class="reject-line" v-if="Number(item.status) === 31 && item.auditRemark">
					驳回理由：{{ item.auditRemark }}
				</view>

				<view class="card-footer">
					<view class="fee-info">
						<text>手续费：</text>
						<text class="fee-val">{{ formatFee(item.serviceFee) }}</text>
						<text class="time-text">{{ formatShortTime(item.createdDate) }}</text>
					</view>
					<view v-if="Number(item.status) === 20 && canAudit" class="btn-audit-mini">去审核</view>
					<text v-else class="detail-link">详情 ›</text>
				</view>
			</view>

			<view class="list-footer">
				<text v-if="loading">加载中...</text>
				<text v-else-if="hasMore" class="load-more-link" @click="loadMore">点击加载更多</text>
				<text v-else>已显示全部记录</text>
			</view>
		</view>

		<!-- 审核 / 详情弹窗 -->
		<uv-popup ref="detailPopup" mode="bottom" round="24">
			<view class="sheet-wrap" v-if="currentItem">
				<view class="sheet-header">
					<text class="sheet-title">{{ isPending && canAudit ? '权益转让审核' : '权益转让详情' }}</text>
					<view class="sheet-close" @click="closeDetail">
						<uv-icon name="close" color="#999999" size="18"></uv-icon>
					</view>
				</view>

				<scroll-view scroll-y class="sheet-body">
					<view class="info-box">
						<view class="info-row">
							<text class="info-label">转让单号</text>
							<text class="info-value">#{{ currentItem.transferId }}</text>
						</view>
						<view class="info-row">
							<text class="info-label">权益卡</text>
							<text class="info-value info-strong">{{ currentItem.cardName || 'VIP权益卡' }}</text>
						</view>
						<view class="info-row" v-if="currentItem.storeName">
							<text class="info-label">所属门店</text>
							<text class="info-value">{{ currentItem.storeName }}</text>
						</view>
						<view class="info-row">
							<text class="info-label">转让人</text>
							<text class="info-value">{{ personFull(currentItem.fromNickname, currentItem.fromPhone) }}</text>
						</view>
						<view class="info-row">
							<text class="info-label">受让人</text>
							<text class="info-value">{{ personFull(currentItem.toNickname, currentItem.toPhone) }}</text>
						</view>
						<view class="info-row">
							<text class="info-label">转让手续费</text>
							<text class="info-value info-orange">{{ formatFee(currentItem.serviceFee) }}</text>
						</view>
						<view class="info-row">
							<text class="info-label">当前状态</text>
							<text class="status-pill" :class="getStatusMeta(currentItem.status).cls">
								{{ getStatusMeta(currentItem.status).text }}
							</text>
						</view>
						<view class="info-row">
							<text class="info-label">发起时间</text>
							<text class="info-value">{{ currentItem.createdDate || '-' }}</text>
						</view>
						<view class="info-row" v-if="currentItem.confirmDeadline">
							<text class="info-label">确认截止</text>
							<text class="info-value">{{ currentItem.confirmDeadline }}</text>
						</view>
						<view class="info-row" v-if="currentItem.effectTime">
							<text class="info-label">生效时间</text>
							<text class="info-value">{{ currentItem.effectTime }}</text>
						</view>
					</view>

					<view v-if="isPending && canAudit" class="notice-box">
						点击「审核通过」后系统将自动复核资质（有效期/黑名单/适用门店/卡状态等），复核不通过将自动驳回并原路退回手续费。
					</view>

					<view v-if="isPending && canAudit" class="reason-section">
						<view class="section-label">驳回理由（驳回时必填）</view>
						<textarea
							class="reason-textarea"
							v-model="auditRemark"
							maxlength="200"
							placeholder="如需驳回，请填写驳回理由"
						/>
					</view>
					<view v-else-if="currentItem.auditRemark" class="reject-detail-box">
						审核备注：{{ currentItem.auditRemark }}
					</view>
				</scroll-view>

				<view class="sheet-footer" v-if="isPending && canAudit">
					<view
						class="btn-outline-red"
						:class="{ 'btn-disabled': submitting }"
						@click="doReject"
					>
						驳回并退费
					</view>
					<view
						class="btn-solid-orange"
						:class="{ 'btn-disabled': submitting }"
						@click="doPass"
					>
						{{ submitting ? '提交中...' : '审核通过' }}
					</view>
				</view>
				<view class="sheet-footer" v-else>
					<view class="btn-solid-gray" @click="closeDetail">关闭</view>
				</view>
			</view>
		</uv-popup>
	</view>
</template>

<script setup>
	import { computed, ref } from 'vue'
	import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
	import { getVipTransferList, auditVipTransfer } from '@/http/api.js'
	import toolTip from '@/util/toast.js'

	const storeAddrId = ref('')
	const storeName = ref('全部门店')
	const canAudit = ref(true)
	const keyword = ref('')
	const statusKey = ref('20')

	const statusTabs = [
		{ value: '20', label: '待审核' },
		{ value: '40', label: '待确认' },
		{ value: '70', label: '已生效' },
		{ value: '', label: '全部' }
	]

	const list = ref([])
	const page = ref(1)
	const limit = 20
	const totalCount = ref(0)
	const loading = ref(false)
	const loadError = ref('')

	const detailPopup = ref()
	const currentItem = ref(null)
	const auditRemark = ref('')
	const submitting = ref(false)
	let reqSeq = 0

	const hasMore = computed(() => list.value.length < totalCount.value)
	const isPending = computed(() => currentItem.value && Number(currentItem.value.status) === 20)

	function safeDecode(val, fallback = '') {
		if (val === undefined || val === null || val === '') return fallback
		try {
			return decodeURIComponent(val)
		} catch (e) {
			return String(val)
		}
	}

	function maskPhone(phone) {
		const text = String(phone || '').trim()
		if (!text) return ''
		return text.replace(/^(\d{3})\d{4}(\d{4})$/, '$1****$2')
	}

	function personFull(nickname, phone) {
		return `${nickname || ''} ${phone || ''}`.trim() || '-'
	}

	function formatFee(fee) {
		const num = Number(fee)
		if (!Number.isNaN(num) && num > 0) {
			return `¥${Number.isInteger(num) ? num : parseFloat(num.toFixed(2))}`
		}
		return '免费'
	}

	function formatShortTime(val) {
		const text = String(val || '')
		return text.length >= 16 ? text.slice(5, 16) : text
	}

	function getStatusMeta(status) {
		switch (Number(status)) {
			case 10:
				return { text: '待付费', cls: 'pill-orange' }
			case 20:
				return { text: '待审核', cls: 'pill-orange' }
			case 31:
				return { text: '已驳回', cls: 'pill-red' }
			case 40:
				return { text: '待受让人确认', cls: 'pill-blue' }
			case 51:
				return { text: '已拒绝', cls: 'pill-gray' }
			case 52:
				return { text: '已超时', cls: 'pill-gray' }
			case 60:
				return { text: '已撤回', cls: 'pill-gray' }
			case 70:
				return { text: '已生效', cls: 'pill-green' }
			default:
				return { text: '未知', cls: 'pill-gray' }
		}
	}

	onLoad((options) => {
		const op = options || {}
		storeAddrId.value = safeDecode(op.storeAddrId, '')
		storeName.value = safeDecode(op.storeName, '全部门店') || '全部门店'
		if (op.canAudit !== undefined) {
			canAudit.value = String(op.canAudit) === '1'
		}
		fetchList(true)
	})

	onPullDownRefresh(() => {
		fetchList(true).finally(() => {
			uni.stopPullDownRefresh()
		})
	})

	onReachBottom(() => {
		loadMore()
	})

	function fetchList(reset = true) {
		const seq = ++reqSeq
		if (reset) {
			page.value = 1
			loadError.value = ''
		}
		loading.value = true

		const params = {
			page: page.value,
			limit
		}
		if (storeAddrId.value !== '') {
			params.storeAddrId = storeAddrId.value
		}
		if (statusKey.value !== '') {
			params.status = statusKey.value
		}
		if (keyword.value.trim()) {
			params.keyword = keyword.value.trim()
		}

		return getVipTransferList(params, reset && list.value.length === 0)
			.then((res) => {
				if (seq !== reqSeq) return
				loading.value = false
				const rows = Array.isArray(res && res.list) ? res.list : []
				totalCount.value = Number(res && res.totalCount) || 0
				if (reset) {
					list.value = rows
				} else {
					list.value = list.value.concat(rows)
				}
			})
			.catch((err) => {
				if (seq !== reqSeq) return
				loading.value = false
				loadError.value = (err && (err.msg || err.message)) || '加载失败，请重试'
				if (reset) {
					list.value = []
					totalCount.value = 0
				}
			})
	}

	function onSearch() {
		fetchList(true)
	}

	function clearSearch() {
		keyword.value = ''
		fetchList(true)
	}

	function selectStatus(val) {
		if (statusKey.value === val) return
		statusKey.value = val
		fetchList(true)
	}

	function loadMore() {
		if (loading.value || !hasMore.value) return
		page.value += 1
		fetchList(false)
	}

	function openDetail(item) {
		currentItem.value = item
		auditRemark.value = ''
		if (detailPopup.value) {
			detailPopup.value.open()
		}
	}

	function closeDetail() {
		if (detailPopup.value) {
			detailPopup.value.close()
		}
	}

	function doPass() {
		if (submitting.value || !currentItem.value) return
		uni.showModal({
			title: '确认审核通过',
			content: '确定审核通过该转让申请吗？系统将自动复核资质。',
			confirmColor: '#E95624',
			success: (res) => {
				if (res.confirm) {
					submitAudit(1)
				}
			}
		})
	}

	function doReject() {
		if (submitting.value || !currentItem.value) return
		if (!auditRemark.value.trim()) {
			return toolTip.message('请填写驳回理由')
		}
		submitAudit(0)
	}

	function submitAudit(pass) {
		submitting.value = true
		auditVipTransfer({
			transferId: currentItem.value.transferId,
			pass,
			remark: auditRemark.value.trim()
		})
			.then(() => {
				submitting.value = false
				toolTip.success(pass === 1 ? '审核已通过' : '已驳回并原路退费')
				closeDetail()
				uni.$emit('memberBadgeDirty')
				fetchList(true)
			})
			.catch(() => {
				submitting.value = false
			})
	}
</script>

<style>
	page {
		background: #F5F5F5;
	}
</style>

<style lang="less" scoped>
	.member-page {
		padding: 24rpx 24rpx 48rpx;
	}

	.filter-card {
		background: #FFFFFF;
		border-radius: 20rpx;
		padding: 24rpx;
		margin-bottom: 18rpx;
	}

	.search-bar {
		display: flex;
		align-items: center;
		background: #F5F5F5;
		border-radius: 999rpx;
		padding: 12rpx 18rpx 12rpx 24rpx;
	}

	.search-input {
		flex: 1;
		font-size: 26rpx;
		color: #222;
		margin-left: 12rpx;
	}

	.clear-btn {
		padding: 0 10rpx;
	}

	.search-action {
		font-size: 24rpx;
		color: #E95624;
		font-weight: 500;
		padding: 6rpx 16rpx;
		border-left: 1rpx solid #E5E5E5;
		margin-left: 6rpx;
	}

	.chip-scroll {
		margin-top: 20rpx;
		white-space: nowrap;
	}

	.chip-row {
		display: flex;
		align-items: center;
		gap: 14rpx;
	}

	.chip {
		font-size: 24rpx;
		color: #666;
		background: #F5F5F5;
		padding: 10rpx 26rpx;
		border-radius: 999rpx;
		flex-shrink: 0;
	}

	.chip-active {
		background: #E95624;
		color: #FFFFFF;
		font-weight: 500;
	}

	.summary-bar {
		font-size: 24rpx;
		color: #888;
		padding: 4rpx 8rpx 16rpx;
	}

	.state-box {
		background: #FFFFFF;
		border-radius: 20rpx;
		padding: 96rpx 32rpx;
		text-align: center;
		font-size: 26rpx;
		color: #999;
	}

	.retry-btn {
		display: inline-block;
		margin-top: 24rpx;
		padding: 14rpx 36rpx;
		border-radius: 999rpx;
		background: #E95624;
		color: #FFFFFF;
		font-size: 26rpx;
	}

	.transfer-card {
		background: #FFFFFF;
		border-radius: 20rpx;
		padding: 26rpx 28rpx;
		margin-bottom: 18rpx;
	}

	.row-top {
		display: flex;
		align-items: flex-start;
		justify-content: space-between;
		gap: 16rpx;
	}

	.card-head-left {
		min-width: 0;
		flex: 1;
	}

	.card-name {
		font-size: 29rpx;
		font-weight: bold;
		color: #222;
	}

	.card-sub {
		font-size: 22rpx;
		color: #999;
		margin-top: 6rpx;
	}

	.status-pill {
		font-size: 22rpx;
		padding: 6rpx 18rpx;
		border-radius: 999rpx;
		font-weight: 500;
		flex-shrink: 0;
	}

	.pill-orange {
		background: #FFF3EB;
		color: #E95624;
	}

	.pill-blue {
		background: #ECF5FF;
		color: #2B7DE9;
	}

	.pill-green {
		background: #EBF8F1;
		color: #18A058;
	}

	.pill-red {
		background: #FEF0F0;
		color: #E53935;
	}

	.pill-gray {
		background: #F3F4F6;
		color: #777777;
	}

	.flow-box {
		margin-top: 20rpx;
		background: #FAFAFA;
		border-radius: 14rpx;
		padding: 18rpx 22rpx;
		display: flex;
		align-items: center;
		justify-content: space-between;
	}

	.flow-side {
		flex: 1;
		min-width: 0;
	}

	.flow-right {
		text-align: right;
	}

	.flow-role {
		font-size: 21rpx;
		color: #999;
	}

	.flow-person {
		font-size: 26rpx;
		font-weight: 600;
		color: #222;
		margin-top: 4rpx;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}

	.flow-phone {
		font-size: 22rpx;
		color: #777;
		margin-top: 2rpx;
	}

	.flow-arrow {
		padding: 0 18rpx;
		font-size: 32rpx;
		font-weight: bold;
		color: #E95624;
		flex-shrink: 0;
	}

	.reject-line {
		margin-top: 14rpx;
		font-size: 23rpx;
		color: #E53935;
		background: #FEF5F5;
		padding: 12rpx 16rpx;
		border-radius: 10rpx;
	}

	.card-footer {
		display: flex;
		align-items: center;
		justify-content: space-between;
		margin-top: 18rpx;
		padding-top: 16rpx;
		border-top: 1rpx solid #F5F5F5;
	}

	.fee-info {
		font-size: 24rpx;
		color: #666;
	}

	.fee-val {
		color: #E95624;
		font-weight: bold;
	}

	.time-text {
		font-size: 22rpx;
		color: #AAAAAA;
		margin-left: 14rpx;
	}

	.btn-audit-mini {
		font-size: 24rpx;
		color: #FFFFFF;
		background: #E95624;
		padding: 10rpx 28rpx;
		border-radius: 999rpx;
		font-weight: 500;
	}

	.detail-link {
		font-size: 24rpx;
		color: #666;
	}

	.list-footer {
		text-align: center;
		padding: 20rpx 0 12rpx;
		font-size: 24rpx;
		color: #999;
	}

	.load-more-link {
		color: #E95624;
	}

	/* 底部弹窗 */
	.sheet-wrap {
		background: #FFFFFF;
		max-height: 85vh;
		display: flex;
		flex-direction: column;
	}

	.sheet-header {
		display: flex;
		align-items: center;
		justify-content: space-between;
		padding: 28rpx 32rpx;
		border-bottom: 1rpx solid #F2F2F2;
	}

	.sheet-title {
		font-size: 31rpx;
		font-weight: bold;
		color: #222;
	}

	.sheet-close {
		padding: 8rpx;
	}

	.sheet-body {
		max-height: 62vh;
		padding: 24rpx 32rpx;
		box-sizing: border-box;
	}

	.info-box {
		background: #F8F8F8;
		border-radius: 16rpx;
		padding: 20rpx 24rpx;
	}

	.info-row {
		display: flex;
		align-items: center;
		justify-content: space-between;
		padding: 12rpx 0;
		font-size: 25rpx;
	}

	.info-label {
		color: #888;
		flex-shrink: 0;
		margin-right: 20rpx;
	}

	.info-value {
		color: #222;
		text-align: right;
	}

	.info-strong {
		font-weight: 600;
	}

	.info-orange {
		color: #E95624;
		font-weight: bold;
	}

	.notice-box {
		margin-top: 20rpx;
		background: #FFF8F5;
		border: 1rpx solid #FFE4D6;
		border-radius: 14rpx;
		padding: 18rpx 20rpx;
		font-size: 23rpx;
		color: #777;
		line-height: 1.55;
	}

	.reason-section {
		margin-top: 22rpx;
		padding-bottom: 16rpx;
	}

	.section-label {
		font-size: 24rpx;
		color: #666;
		margin-bottom: 12rpx;
	}

	.reason-textarea {
		width: 100%;
		height: 140rpx;
		background: #F6F6F6;
		border-radius: 14rpx;
		padding: 18rpx 20rpx;
		font-size: 26rpx;
		color: #222;
		box-sizing: border-box;
	}

	.reject-detail-box {
		margin-top: 20rpx;
		background: #FEF5F5;
		color: #E53935;
		font-size: 25rpx;
		padding: 18rpx 20rpx;
		border-radius: 14rpx;
	}

	.sheet-footer {
		display: flex;
		align-items: center;
		gap: 20rpx;
		padding: 20rpx 32rpx calc(24rpx + env(safe-area-inset-bottom));
		border-top: 1rpx solid #F2F2F2;
		background: #FFFFFF;
	}

	.btn-outline-red {
		flex: 1;
		text-align: center;
		padding: 22rpx 0;
		border-radius: 999rpx;
		border: 2rpx solid #E53935;
		color: #E53935;
		font-size: 28rpx;
		font-weight: 500;
	}

	.btn-solid-orange {
		flex: 1;
		text-align: center;
		padding: 22rpx 0;
		border-radius: 999rpx;
		background: #E95624;
		color: #FFFFFF;
		font-size: 28rpx;
		font-weight: 500;
	}

	.btn-solid-gray {
		flex: 1;
		text-align: center;
		padding: 22rpx 0;
		border-radius: 999rpx;
		background: #F5F5F5;
		color: #333;
		font-size: 28rpx;
		font-weight: 500;
	}

	.btn-disabled {
		opacity: 0.45;
	}
</style>
