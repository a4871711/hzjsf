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
					placeholder="姓名、学校或完整手机号"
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
			<text>共 {{ totalCount }} 条申请记录</text>
		</view>

		<view v-if="loading && list.length === 0" class="state-box">加载中...</view>
		<view v-else-if="loadError && list.length === 0" class="state-box">
			<view>{{ loadError }}</view>
			<view class="retry-btn" @click="fetchList(true)">重新加载</view>
		</view>
		<view v-else-if="list.length === 0" class="state-box">暂无对应的学生认证申请</view>

		<view v-else class="card-list">
			<view
				class="cert-card"
				v-for="item in list"
				:key="item.id"
				@click="openDetail(item)"
			>
				<view class="row-top">
					<view class="member-main">
						<text class="member-name">{{ item.realName || '-' }}</text>
						<text class="member-phone">{{ maskPhone(item.phone) }}</text>
					</view>
					<text class="status-pill" :class="getStatusMeta(item.displayStatus || item.status).cls">
						{{ getStatusMeta(item.displayStatus || item.status).text }}
					</text>
				</view>

				<view class="school-line">
					{{ item.schoolName || '-' }} · 毕业日期 {{ item.graduationDate || '-' }}
				</view>

				<view class="valid-line" v-if="Number(item.displayStatus || item.status) === 2 && item.certifiedDate && item.expiresDate">
					有效期：{{ item.certifiedDate }} 至 {{ item.expiresDate }}（1年）
				</view>

				<view class="reject-line" v-if="Number(item.displayStatus || item.status) === 3 && item.rejectReason">
					驳回原因：{{ item.rejectReason }}
				</view>

				<view class="card-footer">
					<text class="time-text">提交于 {{ item.createTime || '-' }}</text>
					<view v-if="Number(item.status) === 1 && canReview" class="btn-review-mini">查看并审核</view>
					<text v-else class="detail-link">查看资料 ›</text>
				</view>
			</view>

			<view class="list-footer">
				<text v-if="loading">加载中...</text>
				<text v-else-if="hasMore" class="load-more-link" @click="loadMore">点击加载更多</text>
				<text v-else>已显示全部记录</text>
			</view>
		</view>

		<!-- 审核 / 资料弹窗 -->
		<uv-popup ref="detailPopup" mode="bottom" round="24" @close="onPopupClose">
			<view class="sheet-wrap" v-if="currentApp">
				<view class="sheet-header">
					<text class="sheet-title">学生认证资料</text>
					<view class="sheet-close" @click="closeDetail">
						<uv-icon name="close" color="#999999" size="18"></uv-icon>
					</view>
				</view>

				<scroll-view scroll-y class="sheet-body">
					<view class="sheet-user-row">
						<text class="sheet-user-name">{{ currentApp.realName || '-' }} {{ maskPhone(currentRowPhone) }}</text>
						<text class="status-pill" :class="getStatusMeta(currentDisplayStatus).cls">
							{{ getStatusMeta(currentDisplayStatus).text }}
						</text>
					</view>

					<view class="info-box">
						<view class="info-row">
							<text class="info-label">就读学校</text>
							<text class="info-value info-strong">{{ currentApp.schoolName || '-' }}</text>
						</view>
						<view class="info-row">
							<text class="info-label">认证有效期</text>
							<text class="info-value">
								{{ currentApp.certifiedDate && currentApp.expiresDate ? (currentApp.certifiedDate + ' 至 ' + currentApp.expiresDate + '（1年）') : '审核通过后有效1年' }}
							</text>
						</view>
						<view class="info-row">
							<text class="info-label">毕业日期</text>
							<picker
								v-if="isPending && canReview"
								mode="date"
								:value="graduationDate"
								@change="onGradDateChange"
							>
								<view class="date-pick-btn">
									<text>{{ graduationDate || '请选择毕业日期' }}</text>
									<text class="date-pick-arrow">▼</text>
								</view>
							</picker>
							<text v-else class="info-value">{{ currentApp.graduationDate || '-' }}</text>
						</view>
						<view class="info-row" v-if="currentApp.reviewedAt">
							<text class="info-label">审核时间</text>
							<text class="info-value">{{ currentApp.reviewedAt }}</text>
						</view>
					</view>

					<!-- 学生证照片（鉴权下载后展示并支持全屏预览） -->
					<view class="photo-section">
						<view class="section-label">学生证照片（点击可放大查看）</view>
						<view class="photo-box">
							<view v-if="photoLoading" class="photo-tip">正在读取学生证照片...</view>
							<view v-else-if="photoError" class="photo-error">
								<view>{{ photoError }}</view>
								<view class="photo-retry" @click="loadCertPhoto(currentApp.id)">重新加载照片</view>
							</view>
							<image
								v-else-if="photoPath"
								:src="photoPath"
								mode="aspectFit"
								class="cert-photo"
								@click="previewPhoto"
								@error="onPhotoRenderError"
							/>
						</view>
					</view>

					<view v-if="isPending && canReview" class="reason-section">
						<view class="section-label">驳回原因（驳回时必填）</view>
						<textarea
							class="reason-textarea"
							v-model="rejectReason"
							maxlength="500"
							placeholder="如：照片模糊、缺少注册章、非在校生等"
						/>
					</view>
					<view v-else-if="currentApp.rejectReason" class="reject-detail-box">
						驳回原因：{{ currentApp.rejectReason }}
					</view>
				</scroll-view>

				<view class="sheet-footer" v-if="isPending && canReview">
					<view
						class="btn-outline-red"
						:class="{ 'btn-disabled': submitting }"
						@click="submitReview(3)"
					>
						驳回
					</view>
					<view
						class="btn-solid-orange"
						:class="{ 'btn-disabled': submitting || photoLoading || !photoPath }"
						@click="submitReview(2)"
					>
						{{ submitting ? '提交中...' : '审核通过' }}
					</view>
				</view>

				<view class="sheet-footer" v-else>
					<view
						v-if="canManage && currentRowIsLatest && Number(currentDisplayStatus) === 2"
						class="btn-outline-gray"
						@click="doChangeStatus('freeze', '冻结')"
					>
						冻结认证
					</view>
					<view
						v-if="canManage && currentRowIsLatest && (Number(currentApp.status) === 6 || Number(currentApp.status) === 7)"
						class="btn-outline-green"
						@click="doChangeStatus('enable', '启用')"
					>
						恢复启用
					</view>
					<view class="btn-solid-gray" @click="closeDetail">关闭</view>
				</view>
			</view>
		</uv-popup>
	</view>
</template>

<script setup>
	import { computed, ref } from 'vue'
	import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
	import {
		getStudentCertList,
		getStudentCertInfo,
		getStudentCertPhotoUrl,
		reviewStudentCert,
		changeStudentCertStatus
	} from '@/http/api.js'
	import toolTip from '@/util/toast.js'

	const canReview = ref(true)
	const canManage = ref(false)
	const keyword = ref('')
	const statusKey = ref('1')

	const statusTabs = [
		{ value: '1', label: '待审核' },
		{ value: '2', label: '已通过' },
		{ value: '3', label: '已驳回' },
		{ value: '', label: '全部' }
	]

	const list = ref([])
	const page = ref(1)
	const limit = 20
	const totalCount = ref(0)
	const loading = ref(false)
	const loadError = ref('')

	const detailPopup = ref()
	const currentApp = ref(null)
	const currentDisplayStatus = ref(1)
	const currentRowPhone = ref('')
	const currentRowIsLatest = ref(false)
	const graduationDate = ref('')
	const rejectReason = ref('')
	const photoPath = ref('')
	const photoLoading = ref(false)
	const photoError = ref('')
	const submitting = ref(false)

	let listSeq = 0
	let detailSeq = 0

	const hasMore = computed(() => list.value.length < totalCount.value)
	const isPending = computed(() => currentApp.value && Number(currentApp.value.status) === 1)

	function maskPhone(phone) {
		const text = String(phone || '').trim()
		if (!text) return ''
		return text.replace(/^(\d{3})\d{4}(\d{4})$/, '$1****$2')
	}

	function getStatusMeta(status) {
		switch (Number(status)) {
			case 1:
				return { text: '待审核', cls: 'pill-orange' }
			case 2:
				return { text: '已通过', cls: 'pill-green' }
			case 3:
				return { text: '已驳回', cls: 'pill-red' }
			case 4:
				return { text: '已过期', cls: 'pill-gray' }
			case 5:
				return { text: '已注销', cls: 'pill-gray' }
			case 6:
				return { text: '已冻结', cls: 'pill-gray' }
			case 7:
				return { text: '已拉黑', cls: 'pill-red' }
			default:
				return { text: '未认证', cls: 'pill-gray' }
		}
	}

	onLoad((options) => {
		const op = options || {}
		if (op.canReview !== undefined) {
			canReview.value = String(op.canReview) === '1'
		}
		if (op.canManage !== undefined) {
			canManage.value = String(op.canManage) === '1'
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
		const seq = ++listSeq
		if (reset) {
			page.value = 1
			loadError.value = ''
		}
		loading.value = true

		const params = {
			page: page.value,
			limit
		}
		if (keyword.value.trim()) {
			params.keyword = keyword.value.trim()
		}
		if (statusKey.value !== '') {
			params.status = statusKey.value
		}

		return getStudentCertList(params, reset && list.value.length === 0)
			.then((res) => {
				if (seq !== listSeq) return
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
				if (seq !== listSeq) return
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

	function openDetail(row) {
		const seq = ++detailSeq
		currentRowPhone.value = row.phone || ''
		currentRowIsLatest.value = Number(row.currentApplication) === 1
		photoPath.value = ''
		photoError.value = ''
		rejectReason.value = ''

		getStudentCertInfo(row.id)
			.then((res) => {
				if (seq !== detailSeq) return
				const app = (res && res.application) || row
				currentApp.value = app
				currentDisplayStatus.value = (res && res.displayStatus) || app.status || 1
				graduationDate.value = app.graduationDate || ''
				if (detailPopup.value) {
					detailPopup.value.open()
				}
				loadCertPhoto(app.id, seq)
			})
			.catch(() => {})
	}

	function loadCertPhoto(id, seq = detailSeq) {
		photoLoading.value = true
		photoError.value = ''
		photoPath.value = ''
		const token = uni.getStorageSync('token') || ''
		uni.downloadFile({
			url: getStudentCertPhotoUrl(id),
			header: token ? { 'X-Token': token } : {},
			success: (res) => {
				if (seq !== detailSeq) return
				photoLoading.value = false
				const headers = (res && res.header) || {}
				const ct = String(headers['Content-Type'] || headers['content-type'] || '').toLowerCase()
				if (res.statusCode === 200 && res.tempFilePath && (!ct || ct.indexOf('image/') === 0)) {
					photoPath.value = res.tempFilePath
					return
				}
				let errMsg = '学生证照片读取失败，请点击重试'
				if (res && res.tempFilePath && ct.indexOf('application/json') > -1 && typeof uni.getFileSystemManager === 'function') {
					try {
						const raw = uni.getFileSystemManager().readFileSync(res.tempFilePath, 'utf8')
						const parsed = JSON.parse(raw)
						if (parsed && (parsed.msg || parsed.message)) {
							errMsg = parsed.msg || parsed.message
						}
					} catch (e) {}
				}
				photoError.value = errMsg
			},
			fail: () => {
				if (seq !== detailSeq) return
				photoLoading.value = false
				photoError.value = '网络异常，照片读取失败'
			}
		})
	}

	function onPhotoRenderError() {
		photoPath.value = ''
		photoError.value = '照片无法显示（文件缺失或格式异常）'
	}

	function previewPhoto() {
		if (!photoPath.value) return
		uni.previewImage({
			urls: [photoPath.value]
		})
	}

	function onGradDateChange(e) {
		graduationDate.value = (e && e.detail && e.detail.value) || ''
	}

	function closeDetail() {
		if (detailPopup.value) {
			detailPopup.value.close()
		}
	}

	function onPopupClose() {
		detailSeq++
	}

	function submitReview(targetStatus) {
		if (submitting.value || !currentApp.value) return
		if (targetStatus === 3 && !rejectReason.value.trim()) {
			return toolTip.message('请填写驳回原因')
		}
		if (targetStatus === 2) {
			if (photoLoading.value || !photoPath.value) {
				return toolTip.message('请等待学生证照片加载完成')
			}
			if (!graduationDate.value) {
				return toolTip.message('请确认毕业日期')
			}
		}

		const doSubmit = () => {
			submitting.value = true
			reviewStudentCert({
				id: currentApp.value.id,
				status: targetStatus,
				graduationDate: graduationDate.value,
				rejectReason: rejectReason.value.trim()
			})
				.then(() => {
					submitting.value = false
					toolTip.success(targetStatus === 2 ? '认证已通过' : '认证已驳回')
					closeDetail()
					uni.$emit('memberBadgeDirty')
					fetchList(true)
				})
				.catch(() => {
					submitting.value = false
				})
		}

		if (targetStatus === 2) {
			uni.showModal({
				title: '确认审核通过',
				content: `确认通过 ${currentApp.value.realName || ''} 的学生认证？（毕业日期：${graduationDate.value}）`,
				confirmColor: '#E95624',
				success: (res) => {
					if (res.confirm) doSubmit()
				}
			})
		} else {
			doSubmit()
		}
	}

	function doChangeStatus(action, label) {
		if (submitting.value || !currentApp.value) return
		const note = action === 'enable' ? '启用后仍按原认证到期日生效。' : '操作后将停止享受学生价。'
		uni.showModal({
			title: `确定${label}认证`,
			content: `确定${label}该学生认证？${note}`,
			confirmColor: '#E95624',
			success: (res) => {
				if (!res.confirm) return
				submitting.value = true
				changeStudentCertStatus({
					id: currentApp.value.id,
					action
				})
					.then(() => {
						submitting.value = false
						toolTip.success(`认证已${label}`)
						closeDetail()
						uni.$emit('memberBadgeDirty')
						fetchList(true)
					})
					.catch(() => {
						submitting.value = false
					})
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

	.cert-card {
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

	.pill-orange {
		background: #FFF3EB;
		color: #E95624;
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

	.school-line {
		margin-top: 14rpx;
		font-size: 26rpx;
		color: #444;
	}

	.valid-line {
		margin-top: 10rpx;
		font-size: 23rpx;
		color: #18A058;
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

	.time-text {
		font-size: 22rpx;
		color: #AAAAAA;
	}

	.btn-review-mini {
		font-size: 24rpx;
		color: #FFFFFF;
		background: #E95624;
		padding: 10rpx 26rpx;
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

	.sheet-user-row {
		display: flex;
		align-items: center;
		justify-content: space-between;
		margin-bottom: 20rpx;
	}

	.sheet-user-name {
		font-size: 30rpx;
		font-weight: bold;
		color: #222;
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
		padding: 10rpx 0;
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

	.date-pick-btn {
		display: flex;
		align-items: center;
		gap: 8rpx;
		background: #FFFFFF;
		border: 1rpx solid #E0E0E0;
		border-radius: 10rpx;
		padding: 8rpx 18rpx;
		font-size: 25rpx;
		color: #222;
	}

	.date-pick-arrow {
		font-size: 18rpx;
		color: #999;
	}

	.photo-section {
		margin-top: 24rpx;
	}

	.section-label {
		font-size: 24rpx;
		color: #666;
		margin-bottom: 12rpx;
	}

	.photo-box {
		background: #F7F8FA;
		border: 1rpx solid #EAEAEA;
		border-radius: 16rpx;
		min-height: 320rpx;
		display: flex;
		align-items: center;
		justify-content: center;
		overflow: hidden;
	}

	.cert-photo {
		width: 100%;
		height: 360rpx;
	}

	.photo-tip {
		font-size: 25rpx;
		color: #888;
	}

	.photo-error {
		text-align: center;
		font-size: 24rpx;
		color: #E53935;
		padding: 24rpx;
	}

	.photo-retry {
		display: inline-block;
		margin-top: 16rpx;
		padding: 10rpx 24rpx;
		border-radius: 999rpx;
		border: 1rpx solid #E95624;
		color: #E95624;
		font-size: 24rpx;
	}

	.reason-section {
		margin-top: 24rpx;
		padding-bottom: 16rpx;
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

	.btn-outline-gray {
		padding: 20rpx 28rpx;
		border-radius: 999rpx;
		border: 1rpx solid #DDDDDD;
		color: #666;
		font-size: 26rpx;
	}

	.btn-outline-green {
		padding: 20rpx 28rpx;
		border-radius: 999rpx;
		border: 1rpx solid #18A058;
		color: #18A058;
		font-size: 26rpx;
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
