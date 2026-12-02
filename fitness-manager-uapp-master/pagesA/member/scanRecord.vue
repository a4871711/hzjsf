<template>
	<view class="member-page">
		<!-- 搜索与筛选 -->
		<view class="filter-card">
			<view class="search-bar">
				<uv-icon name="search" color="#999999" size="16"></uv-icon>
				<input
					class="search-input"
					type="text"
					v-model="keyword"
					placeholder="搜索会员手机号 / 姓名"
					confirm-type="search"
					@confirm="onSearch"
				/>
				<view v-if="keyword" class="clear-btn" @click="clearSearch">
					<uv-icon name="close-circle-fill" color="#CCCCCC" size="16"></uv-icon>
				</view>
				<view class="search-action" @click="onSearch">搜索</view>
			</view>

			<view class="filter-row">
				<view class="chip-group">
					<view
						class="chip"
						:class="{ 'chip-active': rangeKey === item.value }"
						v-for="item in rangeOptions"
						:key="item.value"
						@click="selectRange(item.value)"
					>
						{{ item.label }}
					</view>
				</view>
			</view>
		</view>

		<view class="summary-bar">
			<text>{{ storeName }} · 共 {{ totalCount }} 条扫码开门记录</text>
		</view>

		<view v-if="loading && list.length === 0" class="state-box">加载中...</view>
		<view v-else-if="loadError && list.length === 0" class="state-box">
			<view>{{ loadError }}</view>
			<view class="retry-btn" @click="fetchList(true)">重新加载</view>
		</view>
		<view v-else-if="list.length === 0" class="state-box">当前条件下暂无扫码记录</view>

		<view v-else class="card-list">
			<view class="record-card" v-for="(item, idx) in list" :key="item.id || idx">
				<view class="row-top">
					<view class="member-main">
						<text class="member-name">{{ item.nickname || '未知会员' }}</text>
						<text class="member-phone">{{ maskPhone(item.phone) }}</text>
					</view>
					<text class="status-pill pill-green">开门成功</text>
				</view>

				<view class="row-meta">
					<text class="meta-item">开门门店：<text class="meta-strong">{{ item.storeName || '-' }}</text></text>
					<text
						class="meta-item"
						v-if="item.deviceStoreName && item.deviceStoreName !== item.storeName"
					>
						归属：{{ item.deviceStoreName }}
					</text>
				</view>

				<view class="row-time">{{ formatTime(item.createTime) }}</view>
			</view>

			<view class="list-footer">
				<text v-if="loading">加载中...</text>
				<text v-else-if="hasMore" class="load-more-link" @click="loadMore">点击加载更多</text>
				<text v-else>已显示全部记录</text>
			</view>
		</view>
	</view>
</template>

<script setup>
	import { computed, ref } from 'vue'
	import dayjs from 'dayjs'
	import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
	import { getOpenDoorRecords } from '@/http/api.js'

	const storeAddrId = ref('')
	const storeName = ref('全部门店')
	const keyword = ref('')
	const rangeKey = ref('today')

	const rangeOptions = [
		{ value: 'today', label: '今日' },
		{ value: '7d', label: '近7天' },
		{ value: 'all', label: '全部' }
	]

	const list = ref([])
	const page = ref(1)
	const limit = 20
	const totalCount = ref(0)
	const loading = ref(false)
	const loadError = ref('')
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

	function formatTime(val) {
		if (!val) return '-'
		if (typeof val === 'string') return val.replace('T', ' ').slice(0, 19)
		return dayjs(val).format('YYYY-MM-DD HH:mm:ss')
	}

	onLoad((options) => {
		const op = options || {}
		storeAddrId.value = safeDecode(op.storeAddrId, '')
		storeName.value = safeDecode(op.storeName, '全部门店') || '全部门店'
		keyword.value = safeDecode(op.keyword, '')
		const initRange = safeDecode(op.range, '')
		if (initRange === 'today' || initRange === '7d' || initRange === 'all') {
			rangeKey.value = initRange
		} else if (keyword.value) {
			rangeKey.value = 'all'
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

	function buildTimeRange() {
		const now = dayjs()
		if (rangeKey.value === 'today') {
			return {
				startTime: now.format('YYYY-MM-DD 00:00:00'),
				endTime: now.format('YYYY-MM-DD 23:59:59')
			}
		}
		if (rangeKey.value === '7d') {
			return {
				startTime: now.subtract(6, 'day').format('YYYY-MM-DD 00:00:00'),
				endTime: now.format('YYYY-MM-DD 23:59:59')
			}
		}
		return { startTime: '', endTime: '' }
	}

	function fetchList(reset = true) {
		const seq = ++reqSeq
		if (reset) {
			page.value = 1
			loadError.value = ''
		}
		loading.value = true

		const timeRange = buildTimeRange()
		const params = {
			page: page.value,
			limit,
			result: 1
		}
		if (storeAddrId.value !== '') {
			params.storeAddrId = storeAddrId.value
		}
		if (keyword.value.trim()) {
			params.keyword = keyword.value.trim()
		}
		if (timeRange.startTime && timeRange.endTime) {
			params.startTime = timeRange.startTime
			params.endTime = timeRange.endTime
		}

		return getOpenDoorRecords(params, reset && list.value.length === 0)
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

	function selectRange(val) {
		if (rangeKey.value === val) return
		rangeKey.value = val
		fetchList(true)
	}

	function loadMore() {
		if (loading.value || !hasMore.value) return
		page.value += 1
		fetchList(false)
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

	.filter-row {
		display: flex;
		align-items: center;
		justify-content: space-between;
		margin-top: 20rpx;
		gap: 12rpx;
	}

	.chip-group {
		display: flex;
		align-items: center;
		gap: 10rpx;
	}

	.chip {
		font-size: 23rpx;
		color: #666;
		background: #F5F5F5;
		padding: 10rpx 20rpx;
		border-radius: 999rpx;
		white-space: nowrap;
	}

	.chip-active {
		background: #E95624;
		color: #FFFFFF;
		font-weight: 500;
	}

	.chip-soft-active {
		background: #FFF1EB;
		color: #E95624;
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

	.record-card {
		background: #FFFFFF;
		border-radius: 20rpx;
		padding: 26rpx 28rpx;
		margin-bottom: 18rpx;
	}

	.row-top {
		display: flex;
		align-items: center;
		justify-content: space-between;
		gap: 16rpx;
	}

	.member-main {
		display: flex;
		align-items: baseline;
		gap: 14rpx;
		min-width: 0;
	}

	.member-name {
		font-size: 29rpx;
		font-weight: bold;
		color: #222;
	}

	.member-phone {
		font-size: 24rpx;
		color: #888;
	}

	.status-pill {
		font-size: 22rpx;
		padding: 6rpx 18rpx;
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

	.row-meta {
		display: flex;
		flex-wrap: wrap;
		gap: 10rpx 24rpx;
		margin-top: 16rpx;
		font-size: 24rpx;
		color: #666;
	}

	.meta-strong {
		color: #222;
		font-weight: 500;
	}

	.fail-box {
		margin-top: 16rpx;
		background: #FEF5F5;
		color: #E53935;
		font-size: 24rpx;
		padding: 14rpx 18rpx;
		border-radius: 12rpx;
		line-height: 1.45;
	}

	.row-time {
		margin-top: 16rpx;
		font-size: 22rpx;
		color: #AAAAAA;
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
</style>
