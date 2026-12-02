<template>
	<view class="member-page">
		<!-- 顶部搜索栏与状态筛选 -->
		<view class="filter-card">
			<view class="search-bar">
				<uv-icon name="search" color="#E95624" size="18"></uv-icon>
				<input
					class="search-input"
					type="text"
					v-model="keyword"
					placeholder="直接输入会员姓名或手机号搜索"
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
			<text>{{ storeName }} · 共 {{ totalCount }} 位会员（点击查看详情）</text>
		</view>

		<view v-if="loading && list.length === 0" class="state-box">加载中...</view>
		<view v-else-if="loadError && list.length === 0" class="state-box">
			<view>{{ loadError }}</view>
			<view class="retry-btn" @click="fetchList(true)">重新加载</view>
		</view>
		<view v-else-if="list.length === 0" class="state-box">未搜索到匹配的会员</view>

		<view v-else class="card-list">
			<view
				class="member-card"
				v-for="(item, idx) in list"
				:key="(item.deviceId || item.userId || '') + '_' + idx"
				@click="openDetail(item)"
			>
				<image
					v-if="item.headImgUrl"
					:src="item.headImgUrl"
					mode="aspectFill"
					class="avatar-img"
				/>
				<view v-else class="avatar-circle">
					{{ getInitial(item.nickname) }}
				</view>

				<view class="member-body">
					<view class="row-top">
						<view class="name-line">
							<text class="member-name">{{ item.nickname || '未命名会员' }}</text>
							<text class="member-phone">{{ maskPhone(item.phone) }}</text>
						</view>
						<text class="status-pill" :class="getMemberBadge(item).cls">
							{{ getMemberBadge(item).text }}
						</text>
					</view>

					<view class="card-tags">
						<text class="card-title">{{ item.cardName || item.ctName || '会员卡' }}</text>
						<text v-if="Number(item.autoPay) > 0" class="mini-tag tag-orange">自动续费</text>
						<text v-if="Number(item.wtState) === 1" class="mini-tag tag-blue">已签约</text>
					</view>

					<view class="row-bottom">
						<text class="store-text">{{ item.storeName || '-' }}</text>
						<text class="expire-text">到期 {{ item.validityDate || '-' }}</text>
					</view>
				</view>
			</view>

			<view class="list-footer">
				<text v-if="loading">加载中...</text>
				<text v-else-if="hasMore" class="load-more-link" @click="loadMore">点击加载更多</text>
				<text v-else>已显示全部会员</text>
			</view>
		</view>

		<!-- 会员详情弹窗 -->
		<uv-popup ref="detailPopup" mode="bottom" round="24">
			<view class="sheet-wrap" v-if="currentItem">
				<view class="sheet-header">
					<text class="sheet-title">会员详情</text>
					<view class="sheet-close" @click="closeDetail">
						<uv-icon name="close" color="#999999" size="18"></uv-icon>
					</view>
				</view>

				<scroll-view scroll-y class="sheet-body">
					<view class="detail-head">
						<image
							v-if="currentItem.headImgUrl"
							:src="currentItem.headImgUrl"
							mode="aspectFill"
							class="avatar-img avatar-lg"
						/>
						<view v-else class="avatar-circle avatar-lg">
							{{ getInitial(currentItem.nickname) }}
						</view>
						<view class="detail-user-meta">
							<view class="detail-user-name">
								<text>{{ currentItem.nickname || '未命名会员' }}</text>
								<text class="detail-user-id">ID:{{ currentItem.userId }}</text>
							</view>
							<view class="detail-phone-row" @click="copyPhone(currentItem.phone)">
								<text class="detail-phone">{{ currentItem.phone || '无手机号' }}</text>
								<text v-if="currentItem.phone" class="copy-tag">复制</text>
							</view>
						</view>
					</view>

					<view class="info-box">
						<view class="info-row">
							<text class="info-label">开通门店</text>
							<text class="info-value">{{ currentItem.storeName || '-' }}</text>
						</view>
						<view class="info-row">
							<text class="info-label">可用门店</text>
							<text class="info-value info-wrap">{{ currentItem.supportStoreName || currentItem.storeName || '-' }}</text>
						</view>
						<view class="info-row">
							<text class="info-label">会员卡</text>
							<text class="info-value info-strong">
								{{ currentItem.cardName || '-' }}{{ currentItem.ctName ? '（' + currentItem.ctName + '）' : '' }}
							</text>
						</view>
						<view class="info-row">
							<text class="info-label">会员状态</text>
							<text class="info-value">{{ statusText(currentItem.status) }} / {{ auditStatusText(currentItem.auditStatus) }}</text>
						</view>
						<view class="info-row">
							<text class="info-label">签约 / 续费</text>
							<text class="info-value">{{ wtStateText(currentItem.wtState) }} · 自动续费：{{ Number(currentItem.autoPay) > 0 ? '是' : '否' }}</text>
						</view>
						<view class="info-row">
							<text class="info-label">到期时间</text>
							<text class="info-value info-orange">{{ currentItem.validityDate || '-' }}</text>
						</view>
						<view class="info-row">
							<text class="info-label">购卡时间</text>
							<text class="info-value">{{ formatTime(currentItem.buyTime) }}</text>
						</view>
						<view class="info-row">
							<text class="info-label">后台备注</text>
							<text class="info-value info-wrap">{{ currentItem.remark || '—' }}</text>
						</view>
					</view>
				</scroll-view>

				<view class="sheet-footer">
					<view
						v-if="currentItem.phone"
						class="btn-outline-orange"
						@click="jumpToScanRecords(currentItem)"
					>
						查看TA的扫码记录
					</view>
					<view class="btn-solid-gray" @click="closeDetail">关闭</view>
				</view>
			</view>
		</uv-popup>
	</view>
</template>

<script setup>
	import { computed, ref } from 'vue'
	import dayjs from 'dayjs'
	import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
	import { getStoreMemberList } from '@/http/api.js'
	import toolTip from '@/util/toast.js'

	const storeAddrId = ref('')
	const storeName = ref('全部门店')
	const keyword = ref('')
	const statusKey = ref('all')

	const statusTabs = [
		{ value: 'all', label: '全部' },
		{ value: '1', label: '生效中' },
		{ value: '4', label: '已过期' },
		{ value: '2', label: '已停用' },
		{ value: 'black', label: '黑名单' }
	]

	const list = ref([])
	const page = ref(1)
	const limit = 20
	const totalCount = ref(0)
	const loading = ref(false)
	const loadError = ref('')

	const detailPopup = ref()
	const currentItem = ref(null)
	let reqSeq = 0

	const hasMore = computed(() => list.value.length < totalCount.value)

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

	function getInitial(name) {
		const text = String(name || '').trim()
		return text ? text.slice(0, 1) : '会'
	}

	function formatTime(val) {
		if (!val) return '-'
		if (typeof val === 'string') return val.replace('T', ' ').slice(0, 19)
		return dayjs(val).format('YYYY-MM-DD HH:mm:ss')
	}

	function statusText(status) {
		switch (Number(status)) {
			case 1:
				return '生效中'
			case 2:
				return '已停用'
			case 3:
				return '已转卡'
			case 4:
				return '已过期'
			case 5:
				return '已注销'
			default:
				return '待确认'
		}
	}

	function auditStatusText(auditStatus) {
		return Number(auditStatus) === 2 ? '黑名单' : '正常'
	}

	function wtStateText(wtState) {
		if (Number(wtState) === 1) return '已签约'
		if (Number(wtState) === 2) return '已解约'
		return '未签约'
	}

	function getMemberBadge(item) {
		if (Number(item.auditStatus) === 2) {
			return { text: '黑名单', cls: 'pill-red' }
		}
		const st = Number(item.status)
		if (st === 1) {
			return { text: '生效中', cls: 'pill-green' }
		}
		return { text: statusText(st), cls: 'pill-gray' }
	}

	onLoad((options) => {
		const op = options || {}
		storeAddrId.value = safeDecode(op.storeAddrId, '')
		storeName.value = safeDecode(op.storeName, '全部门店') || '全部门店'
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
		if (keyword.value.trim()) {
			params.keyword = keyword.value.trim()
		}
		if (statusKey.value === 'black') {
			params.auditStatus = 2
		} else if (statusKey.value !== 'all') {
			params.status = statusKey.value
		}

		return getStoreMemberList(params, reset && list.value.length === 0)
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
		if (detailPopup.value) {
			detailPopup.value.open()
		}
	}

	function closeDetail() {
		if (detailPopup.value) {
			detailPopup.value.close()
		}
	}

	function copyPhone(phone) {
		if (!phone) return
		uni.setClipboardData({
			data: String(phone),
			success: () => {
				toolTip.message('手机号已复制')
			}
		})
	}

	function jumpToScanRecords(item) {
		closeDetail()
		const q = [
			`storeAddrId=${encodeURIComponent(storeAddrId.value)}`,
			`storeName=${encodeURIComponent(storeName.value)}`,
			`keyword=${encodeURIComponent(item.phone || '')}`,
			'range=all'
		].join('&')
		uni.navigateTo({
			url: `/pagesA/member/scanRecord?${q}`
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
		padding: 14rpx 18rpx 14rpx 24rpx;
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
		gap: 12rpx;
	}

	.chip {
		font-size: 24rpx;
		color: #666;
		background: #F5F5F5;
		padding: 10rpx 24rpx;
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

	.member-card {
		background: #FFFFFF;
		border-radius: 20rpx;
		padding: 26rpx;
		margin-bottom: 18rpx;
		display: flex;
		align-items: flex-start;
		gap: 22rpx;
	}

	.avatar-img {
		width: 80rpx;
		height: 80rpx;
		border-radius: 50%;
		flex-shrink: 0;
		background: #F5F5F5;
	}

	.avatar-circle {
		width: 80rpx;
		height: 80rpx;
		border-radius: 50%;
		background: #FFF2EC;
		color: #E95624;
		font-size: 30rpx;
		font-weight: bold;
		display: flex;
		align-items: center;
		justify-content: center;
		flex-shrink: 0;
	}

	.avatar-lg {
		width: 88rpx;
		height: 88rpx;
		font-size: 34rpx;
	}

	.member-body {
		flex: 1;
		min-width: 0;
	}

	.row-top {
		display: flex;
		align-items: center;
		justify-content: space-between;
		gap: 12rpx;
	}

	.name-line {
		display: flex;
		align-items: baseline;
		gap: 12rpx;
		min-width: 0;
		flex: 1;
	}

	.member-name {
		font-size: 29rpx;
		font-weight: bold;
		color: #222;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}

	.member-phone {
		font-size: 23rpx;
		color: #888;
		flex-shrink: 0;
	}

	.status-pill {
		font-size: 21rpx;
		padding: 5rpx 16rpx;
		border-radius: 999rpx;
		font-weight: 500;
		flex-shrink: 0;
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

	.card-tags {
		display: flex;
		flex-wrap: wrap;
		align-items: center;
		gap: 10rpx;
		margin-top: 12rpx;
	}

	.card-title {
		font-size: 25rpx;
		color: #333;
		font-weight: 500;
	}

	.mini-tag {
		font-size: 20rpx;
		padding: 4rpx 12rpx;
		border-radius: 8rpx;
	}

	.tag-orange {
		background: #FFF3EB;
		color: #E95624;
	}

	.tag-blue {
		background: #ECF5FF;
		color: #2B7DE9;
	}

	.row-bottom {
		display: flex;
		align-items: center;
		justify-content: space-between;
		margin-top: 12rpx;
		font-size: 23rpx;
		color: #999;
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

	.detail-head {
		display: flex;
		align-items: center;
		gap: 22rpx;
		margin-bottom: 24rpx;
	}

	.detail-user-meta {
		flex: 1;
		min-width: 0;
	}

	.detail-user-name {
		font-size: 30rpx;
		font-weight: bold;
		color: #222;
		display: flex;
		align-items: baseline;
		gap: 12rpx;
	}

	.detail-user-id {
		font-size: 22rpx;
		color: #999;
		font-weight: normal;
	}

	.detail-phone-row {
		display: flex;
		align-items: center;
		gap: 12rpx;
		margin-top: 8rpx;
	}

	.detail-phone {
		font-size: 26rpx;
		color: #666;
	}

	.copy-tag {
		font-size: 20rpx;
		color: #E95624;
		background: #FFF3EE;
		padding: 4rpx 14rpx;
		border-radius: 999rpx;
	}

	.info-box {
		background: #F8F8F8;
		border-radius: 16rpx;
		padding: 20rpx 24rpx;
	}

	.info-row {
		display: flex;
		align-items: flex-start;
		justify-content: space-between;
		padding: 12rpx 0;
		font-size: 25rpx;
		gap: 20rpx;
	}

	.info-label {
		color: #888;
		flex-shrink: 0;
	}

	.info-value {
		color: #222;
		text-align: right;
	}

	.info-wrap {
		max-width: 420rpx;
		word-break: break-all;
	}

	.info-strong {
		font-weight: 600;
	}

	.info-orange {
		color: #E95624;
		font-weight: 600;
	}

	.sheet-footer {
		display: flex;
		align-items: center;
		gap: 20rpx;
		padding: 20rpx 32rpx calc(24rpx + env(safe-area-inset-bottom));
		border-top: 1rpx solid #F2F2F2;
		background: #FFFFFF;
	}

	.btn-outline-orange {
		flex: 1;
		text-align: center;
		padding: 22rpx 0;
		border-radius: 999rpx;
		border: 2rpx solid #E95624;
		color: #E95624;
		font-size: 27rpx;
		font-weight: 500;
	}

	.btn-solid-gray {
		padding: 22rpx 44rpx;
		border-radius: 999rpx;
		background: #F5F5F5;
		color: #333;
		font-size: 27rpx;
		font-weight: 500;
		text-align: center;
	}
</style>
