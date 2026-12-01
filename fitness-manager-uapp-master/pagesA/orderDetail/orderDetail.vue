<template>
	<view class="detail-page">
		<!-- 顶部汇总卡（无顶部分类筛选栏） -->
		<view class="summary-card flx_between">
			<view class="summary-left">{{ storeName }} · {{ dateText }}</view>
			<view class="summary-right">
				<text>共 {{ totalCount }} 笔 · </text>
				<text class="summary-amount">{{ formatMoney(totalAmount) }}元</text>
			</view>
		</view>

		<!-- 交易明细列表 -->
		<view v-if="loading && list.length === 0" class="state-box">加载中...</view>
		<view v-else-if="loadError && list.length === 0" class="state-box">
			<view>{{ loadError }}</view>
			<view class="retry-btn" @click="fetchList(true)">重新加载</view>
		</view>
		<view v-else-if="list.length === 0" class="state-box">当前条件下暂无交易明细</view>

		<view v-else class="tx-list">
			<view class="tx-card" v-for="(item, index) in list" :key="item.id || index">
				<view class="tx-row-1 flx_between">
					<text class="tx-store">{{ formatRowOneLeft(item) }}</text>
					<text class="tx-amount" :class="{ 'is-refund': item.isRefund }">
						{{ formatSignedAmount(item) }}
					</text>
				</view>

				<view class="tx-row-2">{{ item.itemName || '-' }}</view>

				<view class="tx-extra" v-if="item.extra">{{ item.extra }}</view>

				<view class="tx-row-3 flx_between">
					<text class="tx-member">{{ formatMember(item) }}</text>
					<text class="tx-time">{{ formatTradeTime(item.tradeTime) }}</text>
				</view>
			</view>

			<view class="list-footer">
				<text v-if="loading">加载中...</text>
				<text v-else-if="hasMore" class="load-more-link" @click="loadMore">点击加载更多</text>
				<text v-else>已显示全部明细</text>
			</view>
		</view>
	</view>
</template>

<script setup>
	import { computed, ref } from 'vue'
	import dayjs from 'dayjs'
	import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
	import { getManagerTransactions } from '@/http/api.js'

	const bizType = ref('ALL')
	const pageTitle = ref('交易明细')
	const storeAddrId = ref('')
	const storeName = ref('全部门店')
	const sdate = ref(dayjs().format('YYYY-MM-DD 00:00:00'))
	const edate = ref(dayjs().format('YYYY-MM-DD 23:59:59'))
	const dateText = ref(dayjs().format('YYYY-MM-DD'))

	const totalAmount = ref('0')
	const totalCount = ref(0)
	const list = ref([])
	const page = ref(1)
	const limit = 20
	const totalPage = ref(1)
	const loading = ref(false)
	const loadError = ref('')

	const hasMore = computed(() => {
		if (list.value.length < totalCount.value) return true
		return page.value < totalPage.value
	})

	const isSingleDay = computed(() => {
		return String(sdate.value || '').slice(0, 10) === String(edate.value || '').slice(0, 10)
	})

	function safeDecode(val, fallback = '') {
		if (val === undefined || val === null || val === '') return fallback
		try {
			return decodeURIComponent(val)
		} catch (e) {
			return String(val)
		}
	}

	onLoad((options) => {
		const op = options || {}
		bizType.value = safeDecode(op.bizType, 'ALL') || 'ALL'
		pageTitle.value = safeDecode(op.title, '交易明细') || '交易明细'
		storeAddrId.value = safeDecode(op.storeAddrId, '')
		storeName.value = safeDecode(op.storeName, '全部门店') || '全部门店'
		sdate.value = safeDecode(op.sdate, dayjs().format('YYYY-MM-DD 00:00:00'))
		edate.value = safeDecode(op.edate, dayjs().format('YYYY-MM-DD 23:59:59'))
		dateText.value = safeDecode(op.dateText, String(sdate.value).slice(0, 10))

		uni.setNavigationBarTitle({
			title: pageTitle.value
		})

		fetchList(true)
	})

	onPullDownRefresh(() => {
		fetchList(true, true)
	})

	onReachBottom(() => {
		loadMore()
	})

	function fetchList(reset = true, fromPullDown = false) {
		if (loading.value && !reset) return
		if (reset) {
			page.value = 1
			loadError.value = ''
		}
		loading.value = true

		const params = {
			storeAddrId: storeAddrId.value,
			sdate: sdate.value,
			edate: edate.value,
			bizType: bizType.value,
			page: page.value,
			limit
		}

		getManagerTransactions(params, reset && !fromPullDown)
			.then((res) => {
				loading.value = false
				if (fromPullDown) {
					uni.stopPullDownRefresh()
				}
				const data = res || {}
				totalAmount.value = data.totalAmount != null ? data.totalAmount : '0'
				totalCount.value = Number(data.totalCount) || 0
				totalPage.value = Number(data.totalPage) || Math.ceil(totalCount.value / limit) || 1
				const rows = Array.isArray(data.list) ? data.list : []
				if (reset) {
					list.value = rows
				} else {
					list.value = list.value.concat(rows)
				}
			})
			.catch((err) => {
				loading.value = false
				if (fromPullDown) {
					uni.stopPullDownRefresh()
				}
				if (reset) {
					loadError.value = (err && (err.msg || err.message)) || '加载失败，请稍后重试'
				}
			})
	}

	function loadMore() {
		if (loading.value || !hasMore.value) return
		page.value += 1
		fetchList(false)
	}

	function formatMoney(val) {
		if (val === undefined || val === null || val === '') return '0'
		const num = Number(val)
		if (Number.isNaN(num)) return String(val)
		return Number.isInteger(num) ? String(num) : String(parseFloat(num.toFixed(2)))
	}

	function formatSignedAmount(item) {
		if (!item) return '0元'
		const raw = item.amount
		const num = Number(raw)
		if (item.isRefund) {
			if (!Number.isNaN(num)) {
				return `-${formatMoney(Math.abs(num))}元`
			}
			const cleaned = String(raw || '0').replace(/^-+/, '')
			return `-${cleaned}元`
		}
		return `${formatMoney(raw)}元`
	}

	function formatRowOneLeft(item) {
		const sName = item.storeName || ''
		const bLabel = item.bizLabel || ''
		if (bizType.value === 'ALL') {
			if (sName && bLabel) return `${sName} · ${bLabel}`
			return sName || bLabel || '-'
		}
		return sName || bLabel || '-'
	}

	function formatMember(item) {
		const parts = []
		if (item.memberName) parts.push(item.memberName)
		if (item.phone) parts.push(item.phone)
		return parts.length > 0 ? parts.join(' ') : '-'
	}

	function formatTradeTime(val) {
		if (!val) return ''
		const str = String(val).trim()
		if (isSingleDay.value && str.length >= 16) {
			return str.slice(11, 16)
		}
		if (str.length >= 16) {
			return str.slice(5, 16)
		}
		return str
	}
</script>

<style>
	page {
		background: #F5F5F5;
	}
</style>

<style lang="less" scoped>
	.detail-page {
		padding: 24rpx 30rpx 48rpx;
	}

	.summary-card {
		background: #FFFFFF;
		border-radius: 20rpx;
		padding: 28rpx 26rpx;
		margin-bottom: 24rpx;
		gap: 16rpx;
	}

	.summary-left {
		font-size: 26rpx;
		color: #333;
		flex: 1;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}

	.summary-right {
		font-size: 26rpx;
		color: #666;
		flex-shrink: 0;
		white-space: nowrap;
	}

	.summary-amount {
		color: #E95624;
		font-weight: bold;
		font-size: 28rpx;
	}

	.state-box {
		background: #FFFFFF;
		border-radius: 20rpx;
		padding: 80rpx 30rpx;
		text-align: center;
		font-size: 26rpx;
		color: #999;
	}

	.retry-btn {
		display: inline-block;
		margin-top: 24rpx;
		padding: 12rpx 36rpx;
		background: #FAEEE8;
		color: #E95624;
		border-radius: 32rpx;
		font-size: 24rpx;
	}

	.tx-card {
		background: #FFFFFF;
		border-radius: 20rpx;
		padding: 26rpx;
		margin-bottom: 20rpx;
	}

	.tx-row-1 {
		margin-bottom: 14rpx;
	}

	.tx-store {
		font-size: 24rpx;
		color: #666;
		flex: 1;
		margin-right: 16rpx;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}

	.tx-amount {
		font-size: 32rpx;
		font-weight: bold;
		color: #222;
		flex-shrink: 0;
	}

	.tx-amount.is-refund {
		color: #E53935;
	}

	.tx-row-2 {
		font-size: 30rpx;
		font-weight: bold;
		color: #222;
		line-height: 1.4;
		margin-bottom: 12rpx;
	}

	.tx-extra {
		font-size: 22rpx;
		color: #999;
		margin-bottom: 12rpx;
		line-height: 1.4;
	}

	.tx-row-3 {
		font-size: 24rpx;
		color: #999;
	}

	.tx-member {
		flex: 1;
		margin-right: 16rpx;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}

	.tx-time {
		flex-shrink: 0;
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
