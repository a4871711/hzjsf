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
					placeholder="搜索教练姓名 / 会员昵称或手机"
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
						:class="{ 'chip-active': filterKey === item.value }"
						v-for="item in filterTabs"
						:key="item.value"
						@click="selectFilter(item.value)"
					>
						{{ item.label }}
					</view>
				</view>
			</scroll-view>
		</view>

		<view class="summary-bar">
			<text>{{ storeName }} · 共 {{ totalCount }} 条教练评价</text>
		</view>

		<view v-if="loading && list.length === 0" class="state-box">加载中...</view>
		<view v-else-if="loadError && list.length === 0" class="state-box">
			<view>{{ loadError }}</view>
			<view class="retry-btn" @click="fetchList(true)">重新加载</view>
		</view>
		<view v-else-if="list.length === 0" class="state-box">当前条件下暂无教练评价</view>

		<view v-else class="card-list">
			<view
				class="comment-card"
				:class="{ 'comment-card-low': Number(item.score) <= 2 }"
				v-for="item in list"
				:key="item.id"
			>
				<view class="row-top">
					<view class="coach-line">
						<text class="coach-name">{{ item.coachName || '未分配教练' }}</text>
						<text class="store-tag" v-if="item.storeName">· {{ item.storeName }}</text>
					</view>
					<view class="star-box">
						<text
							class="star-icon"
							:class="n <= Number(item.score || 0) ? 'star-on' : 'star-off'"
							v-for="n in 5"
							:key="n"
						>★</text>
						<text class="score-num" :class="{ 'score-low': Number(item.score) <= 2 }">
							{{ Number(item.score || 0) }}.0
						</text>
					</view>
				</view>

				<view class="row-meta">
					<text class="member-meta">
						{{ item.memberNickname || '匿名会员' }} {{ maskPhone(item.memberMobile) }} · {{ formatTime(item.commentTime) }}
					</text>
					<text
						class="reply-pill"
						:class="Number(item.replyStatus) === 1 ? 'pill-green' : 'pill-orange'"
					>
						{{ Number(item.replyStatus) === 1 ? '已回复' : '未回复' }}
					</text>
				</view>

				<view class="comment-content">{{ item.commentContent || '（未填写文字评价）' }}</view>

				<!-- 门店回复历史 -->
				<view class="reply-history" v-if="Array.isArray(item.replyList) && item.replyList.length > 0">
					<view class="reply-item" v-for="(rp, rIdx) in item.replyList" :key="rp.id || rIdx">
						<view class="reply-text">
							<text class="reply-prefix">门店回复：</text>
							<text>{{ rp.replyContent }}</text>
						</view>
						<view class="reply-time" v-if="rp.replyTime">{{ formatTime(rp.replyTime) }}</view>
					</view>
				</view>

				<view class="card-actions" v-if="canDelete || canReply">
					<view v-if="canDelete" class="btn-del" @click="confirmDelete(item)">删除</view>
					<view v-if="canReply" class="btn-reply" @click="openReply(item)">
						{{ Number(item.replyStatus) === 1 ? '继续回复' : '回复评价' }}
					</view>
				</view>
			</view>

			<view class="list-footer">
				<text v-if="loading">加载中...</text>
				<text v-else-if="hasMore" class="load-more-link" @click="loadMore">点击加载更多</text>
				<text v-else>已显示全部评价</text>
			</view>
		</view>

		<!-- 回复评价弹窗 -->
		<uv-popup ref="replyPopup" mode="bottom" round="24">
			<view class="sheet-wrap" v-if="currentComment">
				<view class="sheet-header">
					<text class="sheet-title">回复 {{ currentComment.coachName || '' }} 的评价</text>
					<view class="sheet-close" @click="closeReply">
						<uv-icon name="close" color="#999999" size="18"></uv-icon>
					</view>
				</view>

				<view class="sheet-body">
					<view class="quote-box">
						<view class="quote-meta">
							{{ currentComment.memberNickname || '会员' }} · {{ currentComment.score || 0 }}星
						</view>
						<view class="quote-text">{{ currentComment.commentContent || '（无文字内容）' }}</view>
					</view>

					<view class="quick-row">
						<view
							class="quick-chip"
							v-for="(q, idx) in quickReplies"
							:key="idx"
							@click="replyContent = q.text"
						>
							快捷：{{ q.label }}
						</view>
					</view>

					<textarea
						class="reply-textarea"
						v-model="replyContent"
						maxlength="500"
						placeholder="请输入回复内容，会员可在小程序内看到"
					/>
				</view>

				<view class="sheet-footer">
					<view class="btn-solid-gray" @click="closeReply">取消</view>
					<view
						class="btn-solid-orange"
						:class="{ 'btn-disabled': submitting }"
						@click="submitReply"
					>
						{{ submitting ? '提交中...' : '确认回复' }}
					</view>
				</view>
			</view>
		</uv-popup>
	</view>
</template>

<script setup>
	import { computed, ref } from 'vue'
	import dayjs from 'dayjs'
	import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
	import {
		getCoachCommentList,
		replyCoachComment,
		deleteCoachComment
	} from '@/http/api.js'
	import toolTip from '@/util/toast.js'

	const storeAddrId = ref('')
	const storeName = ref('全部门店')
	const canReply = ref(true)
	const canDelete = ref(true)
	const keyword = ref('')
	const filterKey = ref('all')

	const filterTabs = [
		{ value: 'all', label: '全部' },
		{ value: 'unreplied', label: '未回复' },
		{ value: 'low', label: '低分差评' },
		{ value: 'replied', label: '已回复' }
	]

	const quickReplies = [
		{ label: '感谢好评', text: '感谢您的宝贵评价，我们会继续保持高品质服务！' },
		{ label: '致歉跟进', text: '非常抱歉给您带来不佳体验，店长已第一时间核实整改，期待您的再次监督。' }
	]

	const list = ref([])
	const page = ref(1)
	const limit = 20
	const totalCount = ref(0)
	const loading = ref(false)
	const loadError = ref('')

	const replyPopup = ref()
	const currentComment = ref(null)
	const replyContent = ref('')
	const submitting = ref(false)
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
		if (typeof val === 'string') return val.replace('T', ' ').slice(0, 16)
		return dayjs(val).format('YYYY-MM-DD HH:mm')
	}

	onLoad((options) => {
		const op = options || {}
		storeAddrId.value = safeDecode(op.storeAddrId, '')
		storeName.value = safeDecode(op.storeName, '全部门店') || '全部门店'
		if (op.canReply !== undefined) {
			canReply.value = String(op.canReply) === '1'
		}
		if (op.canDelete !== undefined) {
			canDelete.value = String(op.canDelete) === '1'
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
		if (keyword.value.trim()) {
			params.keyword = keyword.value.trim()
		}
		if (filterKey.value === 'unreplied') {
			params.replyStatus = 0
		} else if (filterKey.value === 'replied') {
			params.replyStatus = 1
		} else if (filterKey.value === 'low') {
			params.maxScore = 2
		}

		return getCoachCommentList(params, reset && list.value.length === 0)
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

	function selectFilter(val) {
		if (filterKey.value === val) return
		filterKey.value = val
		fetchList(true)
	}

	function loadMore() {
		if (loading.value || !hasMore.value) return
		page.value += 1
		fetchList(false)
	}

	function openReply(item) {
		currentComment.value = item
		replyContent.value = ''
		if (replyPopup.value) {
			replyPopup.value.open()
		}
	}

	function closeReply() {
		if (replyPopup.value) {
			replyPopup.value.close()
		}
	}

	function submitReply() {
		if (submitting.value || !currentComment.value) return
		const content = replyContent.value.trim()
		if (!content) {
			return toolTip.message('请输入回复内容')
		}
		submitting.value = true
		replyCoachComment({
			commentId: currentComment.value.id,
			replyContent: content
		})
			.then(() => {
				submitting.value = false
				toolTip.success('回复成功')
				closeReply()
				uni.$emit('memberBadgeDirty')
				fetchList(true)
			})
			.catch(() => {
				submitting.value = false
			})
	}

	function confirmDelete(item) {
		uni.showModal({
			title: '确认删除评价？',
			content: '删除后该条评价将不再展示给会员与后台。',
			confirmColor: '#E53935',
			success: (res) => {
				if (!res.confirm) return
				deleteCoachComment([item.id])
					.then(() => {
						toolTip.success('评价已删除')
						uni.$emit('memberBadgeDirty')
						fetchList(true)
					})
					.catch(() => {})
			}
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

	.comment-card {
		background: #FFFFFF;
		border-radius: 20rpx;
		padding: 26rpx 28rpx;
		margin-bottom: 18rpx;
		border: 2rpx solid transparent;
	}

	.comment-card-low {
		border-color: #FECACA;
	}

	.row-top {
		display: flex;
		align-items: center;
		justify-content: space-between;
		gap: 14rpx;
	}

	.coach-line {
		display: flex;
		align-items: baseline;
		gap: 10rpx;
		min-width: 0;
		flex: 1;
	}

	.coach-name {
		font-size: 29rpx;
		font-weight: bold;
		color: #222;
	}

	.store-tag {
		font-size: 22rpx;
		color: #999;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}

	.star-box {
		display: flex;
		align-items: center;
		gap: 4rpx;
		flex-shrink: 0;
	}

	.star-icon {
		font-size: 26rpx;
		line-height: 1;
	}

	.star-on {
		color: #F59E0B;
	}

	.star-off {
		color: #E0E0E0;
	}

	.score-num {
		font-size: 23rpx;
		font-weight: 600;
		color: #666;
		margin-left: 6rpx;
	}

	.score-low {
		color: #E53935;
	}

	.row-meta {
		display: flex;
		align-items: center;
		justify-content: space-between;
		gap: 12rpx;
		margin-top: 14rpx;
	}

	.member-meta {
		font-size: 23rpx;
		color: #888;
		flex: 1;
		min-width: 0;
	}

	.reply-pill {
		font-size: 21rpx;
		padding: 4rpx 16rpx;
		border-radius: 999rpx;
		flex-shrink: 0;
	}

	.pill-green {
		background: #EBF8F1;
		color: #18A058;
	}

	.pill-orange {
		background: #FFF3EB;
		color: #E95624;
	}

	.comment-content {
		margin-top: 16rpx;
		font-size: 27rpx;
		color: #222;
		line-height: 1.55;
		word-break: break-word;
	}

	.reply-history {
		margin-top: 18rpx;
		background: #F7F8FA;
		border-radius: 14rpx;
		padding: 16rpx 20rpx;
	}

	.reply-item + .reply-item {
		margin-top: 14rpx;
		padding-top: 14rpx;
		border-top: 1rpx solid #ECEEF2;
	}

	.reply-text {
		font-size: 24rpx;
		color: #555;
		line-height: 1.5;
	}

	.reply-prefix {
		color: #E95624;
		font-weight: 500;
	}

	.reply-time {
		font-size: 21rpx;
		color: #AAAAAA;
		margin-top: 6rpx;
	}

	.card-actions {
		display: flex;
		align-items: center;
		justify-content: flex-end;
		gap: 18rpx;
		margin-top: 20rpx;
		padding-top: 18rpx;
		border-top: 1rpx solid #F5F5F5;
	}

	.btn-del {
		font-size: 24rpx;
		color: #E53935;
		border: 1rpx solid #F3D1D1;
		padding: 10rpx 26rpx;
		border-radius: 999rpx;
	}

	.btn-reply {
		font-size: 24rpx;
		color: #FFFFFF;
		background: #E95624;
		padding: 10rpx 28rpx;
		border-radius: 999rpx;
		font-weight: 500;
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

	/* 底部回复弹窗 */
	.sheet-wrap {
		background: #FFFFFF;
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
		padding: 24rpx 32rpx;
	}

	.quote-box {
		background: #F8F8F8;
		border-radius: 14rpx;
		padding: 18rpx 22rpx;
	}

	.quote-meta {
		font-size: 22rpx;
		color: #888;
		margin-bottom: 8rpx;
	}

	.quote-text {
		font-size: 25rpx;
		color: #444;
		line-height: 1.5;
	}

	.quick-row {
		display: flex;
		flex-wrap: wrap;
		gap: 14rpx;
		margin-top: 20rpx;
	}

	.quick-chip {
		font-size: 22rpx;
		color: #E95624;
		background: #FFF3EE;
		padding: 10rpx 22rpx;
		border-radius: 999rpx;
	}

	.reply-textarea {
		margin-top: 20rpx;
		width: 100%;
		height: 180rpx;
		background: #F6F6F6;
		border-radius: 14rpx;
		padding: 18rpx 20rpx;
		font-size: 26rpx;
		color: #222;
		box-sizing: border-box;
	}

	.sheet-footer {
		display: flex;
		align-items: center;
		gap: 20rpx;
		padding: 20rpx 32rpx calc(24rpx + env(safe-area-inset-bottom));
		border-top: 1rpx solid #F2F2F2;
	}

	.btn-solid-gray {
		flex: 1;
		text-align: center;
		padding: 22rpx 0;
		border-radius: 999rpx;
		background: #F5F5F5;
		color: #555;
		font-size: 28rpx;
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

	.btn-disabled {
		opacity: 0.45;
	}
</style>
