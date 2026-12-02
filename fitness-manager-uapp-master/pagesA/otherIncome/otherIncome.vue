<template>
	<view class="other-page">
		<!-- 顶部汇总与搜索卡 -->
		<view class="header-card">
			<view class="summary-top">
				<view class="summary-left">
					<view class="summary-meta">{{ storeName }} · {{ dateText }}</view>
					<view class="summary-amount-row">
						<text class="summary-num" :class="{ 'summary-num-refund': isRefundMode && hasPositiveTotal }">
							{{ summaryAmountDisplay }}
						</text>
						<text class="summary-unit">元</text>
						<text class="summary-count">共 {{ totalCount }} 笔</text>
					</view>
				</view>
				<view
					class="btn-add-soft"
					:class="{ 'btn-add-soft-refund': isRefundMode }"
					@click="openForm(null)"
				>
					{{ isRefundMode ? '+ 记退费' : '+ 记一笔' }}
				</view>
			</view>

			<view class="search-bar">
				<uv-icon name="search" color="#999999" size="16"></uv-icon>
				<input
					class="search-input"
					type="text"
					v-model="keyword"
					:placeholder="searchPlaceholder"
					confirm-type="search"
					@confirm="onSearch"
				/>
				<view v-if="keyword" class="clear-btn" @click="clearSearch">
					<uv-icon name="close-circle-fill" color="#CCCCCC" size="16"></uv-icon>
				</view>
				<view class="search-action" @click="onSearch">搜索</view>
			</view>
		</view>

		<!-- 列表状态 -->
		<view v-if="loading && list.length === 0" class="state-box">加载中...</view>
		<view v-else-if="loadError && list.length === 0" class="state-box">
			<view>{{ loadError }}</view>
			<view class="retry-btn" @click="fetchList(true)">重新加载</view>
		</view>
		<view v-else-if="list.length === 0" class="state-box">
			<view>{{ isRefundMode ? '当前条件下暂无退费记录' : '当前条件下暂无其他收入记录' }}</view>
			<view
				class="empty-add-link"
				:class="{ 'empty-add-link-refund': isRefundMode }"
				@click="openForm(null)"
			>
				{{ isRefundMode ? '点击「+ 记退费」立即录入' : '点击「+ 记一笔」立即录入' }}
			</view>
		</view>

		<!-- 逐笔核对流水卡片列表 -->
		<view v-else class="card-list">
			<view class="income-card" v-for="item in list" :key="item.id">
				<view class="row-top">
					<view class="top-left">
						<view class="title-line">
							<text class="seq-badge" :class="{ 'seq-badge-refund': isRefundMode }">
								第{{ item.seqNo }}笔
							</text>
							<text class="item-title">{{ item.itemName || defaultItemLabel }}</text>
						</view>
						<view class="meta-tags">
							<text class="pay-tag" :class="{ 'pay-tag-refund': isRefundMode }">
								{{ item.payMethod || '其他' }}
							</text>
							<text class="store-tag" v-if="item.storeName">{{ item.storeName }}</text>
						</view>
					</view>
					<view class="amount-box">
						<text class="amount-val" :class="{ 'amount-val-refund': isRefundMode }">
							{{ isRefundMode ? '-' : '+' }}{{ formatMoney(item.amount) }}
						</text>
						<text class="amount-unit">元</text>
					</view>
				</view>

				<view class="remark-box" v-if="item.remark">{{ item.remark }}</view>

				<!-- 凭证缩略图 -->
				<view class="voucher-strip" v-if="item.voucherUrls && item.voucherUrls.length > 0">
					<view
						class="voucher-card-tile"
						v-for="vKey in item.voucherUrls"
						:key="vKey"
					>
						<image
							v-if="voucherCache[vKey] && voucherCache[vKey].status === 'loaded'"
							class="voucher-thumb"
							:src="voucherCache[vKey].path"
							mode="aspectFill"
							@click="previewRecordVouchers(item.voucherUrls, vKey)"
							@error="markVoucherError(vKey)"
						/>
						<view
							v-else-if="voucherCache[vKey] && voucherCache[vKey].status === 'error'"
							class="voucher-placeholder voucher-error"
							@click="ensureVoucherLoaded(vKey, true)"
						>
							重试
						</view>
						<view v-else class="voucher-placeholder">加载中</view>
					</view>
				</view>

				<view class="row-footer">
					<text class="time-text">
						{{ item.incomeTime || '-' }}{{ item.operatorName ? ' · ' + item.operatorName : '' }}
					</text>
					<view class="op-actions">
						<text
							v-if="item.editCount > 0"
							class="op-logs"
							@click="openLogs(item)"
						>
							修改记录({{ item.editCount }})
						</text>
						<text v-if="item.canEdit" class="op-edit" @click="openForm(item)">编辑</text>
						<text v-if="item.canEdit" class="op-del" @click="confirmDelete(item)">删除</text>
						<text v-if="!item.canEdit" class="op-locked">历史仅管理员可改</text>
					</view>
				</view>
			</view>

			<view class="list-footer">
				<text v-if="loading">加载中...</text>
				<text v-else-if="hasMore" class="load-more-link" @click="loadMore">点击加载更多</text>
				<text v-else>已显示全部记录</text>
			</view>
		</view>

		<!-- 底部吸底主按钮 -->
		<view class="bottom-bar">
			<view
				class="btn-add-main"
				:class="{ 'btn-add-main-refund': isRefundMode }"
				@click="openForm(null)"
			>
				{{ isRefundMode ? '+ 记一笔退费' : '+ 记一笔其他收入' }}
			</view>
		</view>

		<!-- 记一笔 / 编辑弹窗（灰底白卡分组式） -->
		<uv-popup ref="formPopup" mode="bottom" round="24">
			<view class="sheet-wrap">
				<view class="sheet-header">
					<view class="sheet-side"></view>
					<text class="sheet-title">{{ sheetTitle }}</text>
					<view class="sheet-side sheet-close" @click="closeForm">
						<uv-icon name="close" color="#999999" size="18"></uv-icon>
					</view>
				</view>

				<scroll-view scroll-y class="sheet-body">
					<!-- 金额聚焦白卡 -->
					<view class="form-card amount-card">
						<view class="amount-label">{{ isRefundMode ? '退费金额（元）' : '收款金额（元）' }}</view>
						<view class="amount-input-row">
							<text class="currency-sign" :class="{ 'currency-sign-refund': isRefundMode }">¥</text>
							<input
								class="amount-input"
								type="digit"
								v-model="form.amount"
								placeholder="0.00"
								placeholder-style="color:#D0D4DA"
							/>
						</view>
					</view>

					<!-- 主表单分组白卡（方式与项目纯手动填写） -->
					<view class="form-card group-card">
						<view class="form-row">
							<text class="form-label">{{ isRefundMode ? '退费方式' : '收款方式' }}</text>
							<input
								class="form-input"
								type="text"
								maxlength="64"
								v-model="form.payMethod"
								:placeholder="payMethodPlaceholder"
								placeholder-style="color:#B5B9C0"
							/>
						</view>

						<view class="form-row">
							<text class="form-label">{{ isRefundMode ? '退费项目' : '收入项目' }}</text>
							<input
								class="form-input"
								type="text"
								maxlength="128"
								v-model="form.itemName"
								:placeholder="itemNamePlaceholder"
								placeholder-style="color:#B5B9C0"
							/>
						</view>

						<view class="form-row">
							<text class="form-label">归属门店</text>
							<view v-if="storeLocked" class="form-static">{{ lockedStoreName }}</view>
							<picker
								v-else
								class="form-picker"
								mode="selector"
								:range="storeOptions"
								range-key="storeName"
								:value="storePickerIndex"
								@change="onStorePickerChange"
							>
								<view class="picker-val">
									<text :class="{ 'placeholder-text': !selectedFormStoreName }">
										{{ selectedFormStoreName || '请选择门店' }}
									</text>
									<uv-icon name="arrow-right" color="#CCCCCC" size="13"></uv-icon>
								</view>
							</picker>
						</view>

						<view class="form-row-time">
							<view class="time-row-head">
								<text class="form-label">{{ isRefundMode ? '退费时间' : '入账时间' }}</text>
								<text class="time-hint">
									{{ canEditHistory ? '精确到时分秒' : '管家仅可录入/修改当天' }}
								</text>
							</view>
							<view class="time-pickers">
								<picker
									v-if="canEditHistory"
									class="time-picker-box"
									mode="date"
									:value="form.datePart"
									:end="todayDate"
									@change="onDateChange"
								>
									<view class="time-pill">
										<text class="time-pill-text">{{ form.datePart }}</text>
										<text class="time-pill-arrow">▼</text>
									</view>
								</picker>
								<view v-else class="time-picker-box">
									<view class="time-pill time-pill-locked">
										<text class="time-pill-text">{{ form.datePart }}</text>
										<text class="time-pill-lock">仅今日</text>
									</view>
								</view>

								<picker
									class="time-picker-box"
									mode="multiSelector"
									:range="clockRange"
									:value="clockIndex"
									@change="onClockChange"
								>
									<view class="time-pill">
										<text class="time-pill-text">{{ form.clockPart }}</text>
										<text class="time-pill-arrow">▼</text>
									</view>
								</picker>
							</view>
						</view>
					</view>

					<!-- 备注 + 凭证图片上传白卡 -->
					<view class="form-card remark-card">
						<view class="remark-head">
							<text class="form-label">备注说明</text>
							<text class="optional-tag">（选填）</text>
						</view>
						<textarea
							class="remark-textarea"
							v-model="form.remark"
							maxlength="500"
							:placeholder="remarkPlaceholder"
							placeholder-style="color:#B5B9C0"
						/>

						<!-- 备注后面的凭证图片上传 -->
						<view class="voucher-upload-section">
							<view class="voucher-head">
								<view class="voucher-head-left">
									<text class="form-label">凭证图片</text>
									<text class="optional-tag">（选填，最多3张）</text>
								</view>
								<text class="voucher-count">{{ form.voucherUrls.length }}/3</text>
							</view>

							<view class="voucher-grid">
								<view
									class="voucher-item"
									v-for="(vKey, vIdx) in form.voucherUrls"
									:key="vKey"
								>
									<image
										v-if="voucherCache[vKey] && voucherCache[vKey].status === 'loaded'"
										class="voucher-img"
										:src="voucherCache[vKey].path"
										mode="aspectFill"
										@click="previewRecordVouchers(form.voucherUrls, vKey)"
										@error="markVoucherError(vKey)"
									/>
									<view
										v-else-if="voucherCache[vKey] && voucherCache[vKey].status === 'error'"
										class="voucher-img-fallback voucher-error"
										@click="ensureVoucherLoaded(vKey, true)"
									>
										重试
									</view>
									<view v-else class="voucher-img-fallback">加载中</view>

									<view class="voucher-del" @click.stop="removeFormVoucher(vIdx)">×</view>
								</view>

								<view
									v-if="form.voucherUrls.length < 3"
									class="voucher-add-box"
									:class="{ 'btn-disabled': uploadingVoucher }"
									@click="chooseAndUploadVoucher"
								>
									<text class="voucher-add-plus">{{ uploadingVoucher ? '…' : '+' }}</text>
									<text class="voucher-add-text">{{ uploadingVoucher ? '上传中' : '上传图片' }}</text>
								</view>
							</view>
						</view>
					</view>
				</scroll-view>

				<view class="sheet-footer" v-if="editingId">
					<view class="btn-solid-gray" @click="closeForm">取消</view>
					<view
						class="btn-solid-orange"
						:class="{ 'btn-solid-refund': isRefundMode, 'btn-disabled': submitting || uploadingVoucher }"
						@click="handleSubmit(false)"
					>
						{{ submitting ? '保存中...' : '保存修改' }}
					</view>
				</view>

				<view class="sheet-footer" v-else>
					<view
						class="btn-outline-orange"
						:class="{ 'btn-outline-refund': isRefundMode, 'btn-disabled': submitting || uploadingVoucher }"
						@click="handleSubmit(true)"
					>
						保存并再记一笔
					</view>
					<view
						class="btn-solid-orange"
						:class="{ 'btn-solid-refund': isRefundMode, 'btn-disabled': submitting || uploadingVoucher }"
						@click="handleSubmit(false)"
					>
						{{ submitting ? '保存中...' : '保存' }}
					</view>
				</view>
			</view>
		</uv-popup>

		<!-- 修改记录弹窗 -->
		<uv-popup ref="logsPopup" mode="bottom" round="24">
			<view class="sheet-wrap">
				<view class="sheet-header">
					<view class="sheet-side"></view>
					<text class="sheet-title">修改记录</text>
					<view class="sheet-side sheet-close" @click="closeLogs">
						<uv-icon name="close" color="#999999" size="18"></uv-icon>
					</view>
				</view>

				<view class="logs-sub" v-if="activeLogRecord">
					第{{ activeLogRecord.seqNo }}笔 · {{ activeLogRecord.itemName || defaultItemLabel }}
				</view>

				<scroll-view scroll-y class="logs-body">
					<view v-if="logsLoading" class="logs-state">加载中...</view>
					<view v-else-if="logsError" class="logs-state">{{ logsError }}</view>
					<view v-else-if="logsList.length === 0" class="logs-state">暂无修改记录</view>
					<view v-else class="logs-list">
						<view class="log-card" v-for="log in logsList" :key="log.id">
							<view class="log-head">
								<view class="log-who">
									<text class="log-operator">{{ log.operatorName || '系统' }}</text>
									<text class="log-action-tag">{{ log.actionLabel }}</text>
								</view>
								<text class="log-time">{{ log.createdAt || '-' }}</text>
							</view>
							<view class="log-lines">
								<view class="log-line" v-for="(line, lIdx) in log.summaryLines" :key="lIdx">
									• {{ line }}
								</view>
							</view>
						</view>
					</view>
				</scroll-view>
			</view>
		</uv-popup>
	</view>
</template>

<script setup>
	import { computed, ref } from 'vue'
	import dayjs from 'dayjs'
	import { onLoad, onPullDownRefresh, onReachBottom } from '@dcloudio/uni-app'
	import {
		getStoreList,
		getOtherIncomeList,
		saveOtherIncome,
		updateOtherIncome,
		deleteOtherIncome,
		getOtherIncomeLogs,
		getOtherIncomeUploadUrl,
		getOtherIncomeVoucherUrl
	} from '@/http/api.js'
	import toolTip from '@/util/toast.js'

	const pad2 = (n) => String(n).padStart(2, '0')
	const HOURS = Array.from({ length: 24 }, (_, i) => pad2(i))
	const MIN_SECS = Array.from({ length: 60 }, (_, i) => pad2(i))
	const clockRange = [HOURS, MIN_SECS, MIN_SECS]
	const MAX_VOUCHERS = 3

	const recordType = ref(1)
	const storeAddrId = ref('')
	const storeName = ref('全部门店')
	const sdate = ref(dayjs().format('YYYY-MM-DD 00:00:00'))
	const edate = ref(dayjs().format('YYYY-MM-DD 23:59:59'))
	const dateText = ref(dayjs().format('YYYY-MM-DD'))
	const todayDate = ref(dayjs().format('YYYY-MM-DD'))

	const user = uni.getStorageSync('user') || {}
	const isSuperAdmin = Number(user.userId) === 1
	// 后端列表接口会返回精确角色判定 canEditHistory，初始化时超管默认 true、普通角色默认 false
	const canEditHistory = ref(isSuperAdmin)

	const keyword = ref('')
	const totalAmount = ref('0')
	const totalCount = ref(0)
	const list = ref([])
	const page = ref(1)
	const limit = 20
	const totalPage = ref(1)
	const loading = ref(false)
	const loadError = ref('')

	// 凭证图片本地临时路径缓存：{ [key]: { status: 'loading' | 'loaded' | 'error', path: string } }
	const voucherCache = ref({})

	// 门店选项（用于记账弹窗）
	const storeOptions = ref([])
	const storePickerIndex = ref(0)

	// 表单弹窗状态
	const formPopup = ref()
	const editingId = ref(null)
	const submitting = ref(false)
	const uploadingVoucher = ref(false)
	const clockIndex = ref([0, 0, 0])
	const form = ref({
		amount: '',
		payMethod: '',
		itemName: '',
		storeAddrId: '',
		datePart: dayjs().format('YYYY-MM-DD'),
		clockPart: dayjs().format('HH:mm:ss'),
		remark: '',
		voucherUrls: []
	})

	// 修改记录弹窗状态
	const logsPopup = ref()
	const activeLogRecord = ref(null)
	const logsLoading = ref(false)
	const logsError = ref('')
	const logsList = ref([])

	let reqSeq = 0
	let logsReqSeq = 0

	const isRefundMode = computed(() => recordType.value === 2)
	const defaultItemLabel = computed(() => (isRefundMode.value ? '退费' : '其他收入'))
	const hasPositiveTotal = computed(() => Number(totalAmount.value) > 0)

	const summaryAmountDisplay = computed(() => {
		const num = Number(totalAmount.value)
		if (isRefundMode.value && !Number.isNaN(num) && num > 0) {
			return `-${formatMoney(num)}`
		}
		return formatMoney(totalAmount.value)
	})

	const searchPlaceholder = computed(() => {
		return isRefundMode.value
			? '搜索退费方式、退费项目或备注'
			: '搜索收款方式、收入项目或备注'
	})

	const sheetTitle = computed(() => {
		if (isRefundMode.value) {
			return editingId.value ? '编辑退费记录' : '记一笔退费'
		}
		return editingId.value ? '编辑其他收入' : '记一笔其他收入'
	})

	const payMethodPlaceholder = computed(() => {
		return isRefundMode.value
			? '如：小程序原路返回、线下转账、现金'
			: '如：现金、门店二维码、POS刷卡'
	})

	const itemNamePlaceholder = computed(() => {
		return isRefundMode.value
			? '如：会员卡退费、私教退费、押金退还'
			: '如：散客次卡、饮品、线下办卡'
	})

	const remarkPlaceholder = computed(() => {
		return isRefundMode.value
			? '可填退款人、原订单号、退费原因等'
			: '可填付款人、小票尾号、收据编号等'
	})

	const hasMore = computed(() => {
		if (list.value.length < totalCount.value) return true
		return page.value < totalPage.value
	})

	const storeLocked = computed(() => {
		return !isSuperAdmin && storeOptions.value.length <= 1
	})

	const lockedStoreName = computed(() => {
		if (storeOptions.value.length === 1) {
			return storeOptions.value[0].storeName || '当前门店'
		}
		return storeName.value !== '全部门店' ? storeName.value : (user.storeName || '当前门店')
	})

	const selectedFormStoreName = computed(() => {
		if (!form.value.storeAddrId) return ''
		const matched = storeOptions.value.find(
			(s) => String(s.storeAddrId) === String(form.value.storeAddrId)
		)
		return matched ? matched.storeName : ''
	})

	function safeDecode(val, fallback = '') {
		if (val === undefined || val === null || val === '') return fallback
		try {
			return decodeURIComponent(val)
		} catch (e) {
			return String(val)
		}
	}

	function formatMoney(val) {
		if (val === undefined || val === null || val === '') return '0'
		const num = Number(val)
		if (Number.isNaN(num)) return String(val)
		return Number.isInteger(num) ? String(num) : String(parseFloat(num.toFixed(2)))
	}

	onLoad((options) => {
		const op = options || {}
		recordType.value = Number(safeDecode(op.recordType, '1')) === 2 ? 2 : 1
		storeAddrId.value = safeDecode(op.storeAddrId, '')
		storeName.value = safeDecode(op.storeName, '全部门店') || '全部门店'
		sdate.value = safeDecode(op.sdate, dayjs().format('YYYY-MM-DD 00:00:00'))
		edate.value = safeDecode(op.edate, dayjs().format('YYYY-MM-DD 23:59:59'))
		dateText.value = safeDecode(op.dateText, String(sdate.value).slice(0, 10))
		todayDate.value = dayjs().format('YYYY-MM-DD')

		uni.setNavigationBarTitle({
			title: isRefundMode.value ? '退费明细' : '其他收入明细'
		})

		loadAuthorizedStores()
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

	function loadAuthorizedStores() {
		getStoreList({ page: 1, limit: 200, storeName: '', storePhone: '', status: 1 })
			.then((res) => {
				const rows = Array.isArray(res && res.list) ? res.list : []
				storeOptions.value = rows
				syncDefaultFormStore()
			})
			.catch(() => {})
	}

	function syncDefaultFormStore(preferredId = '') {
		const targetId = preferredId || storeAddrId.value
		if (targetId) {
			const idx = storeOptions.value.findIndex(
				(s) => String(s.storeAddrId) === String(targetId)
			)
			if (idx >= 0) {
				storePickerIndex.value = idx
				form.value.storeAddrId = storeOptions.value[idx].storeAddrId
				return
			}
			form.value.storeAddrId = targetId
			return
		}
		if (storeOptions.value.length === 1) {
			storePickerIndex.value = 0
			form.value.storeAddrId = storeOptions.value[0].storeAddrId
		} else {
			storePickerIndex.value = 0
			form.value.storeAddrId = ''
		}
	}

	function fetchList(reset = true) {
		const seq = ++reqSeq
		if (reset) {
			page.value = 1
			loadError.value = ''
		}
		loading.value = true

		const params = {
			recordType: recordType.value,
			sdate: sdate.value,
			edate: edate.value,
			page: page.value,
			limit
		}
		if (storeAddrId.value !== '') {
			params.storeAddrId = storeAddrId.value
		}
		if (keyword.value.trim()) {
			params.keyword = keyword.value.trim()
		}

		return getOtherIncomeList(params, reset && list.value.length === 0)
			.then((res) => {
				if (seq !== reqSeq) return
				loading.value = false
				const data = res || {}
				const rows = Array.isArray(data.list) ? data.list : []
				totalAmount.value = data.totalAmount != null ? data.totalAmount : '0'
				totalCount.value = Number(data.totalCount) || 0
				totalPage.value = Number(data.totalPage) || 1
				if (typeof data.canEditHistory === 'boolean') {
					canEditHistory.value = data.canEditHistory
				}
				if (data.todayDate) {
					todayDate.value = String(data.todayDate)
				}
				if (reset) {
					list.value = rows
				} else {
					list.value = list.value.concat(rows)
				}
				preloadVouchersForRows(rows)
			})
			.catch((err) => {
				if (seq !== reqSeq) return
				loading.value = false
				loadError.value = (err && (err.msg || err.message)) || '加载失败，请重试'
				if (reset) {
					list.value = []
					totalCount.value = 0
					totalAmount.value = '0'
				}
			})
	}

	function preloadVouchersForRows(rows) {
		if (!Array.isArray(rows)) return
		rows.forEach((row) => {
			if (row && Array.isArray(row.voucherUrls)) {
				row.voucherUrls.forEach((key) => ensureVoucherLoaded(key, false))
			}
		})
	}

	function setVoucherState(key, state) {
		voucherCache.value = {
			...voucherCache.value,
			[key]: state
		}
	}

	function ensureVoucherLoaded(key, force = false) {
		if (!key) return
		const cur = voucherCache.value[key]
		if (!force && cur && (cur.status === 'loading' || cur.status === 'loaded')) {
			return
		}
		setVoucherState(key, { status: 'loading', path: '' })
		const token = uni.getStorageSync('token') || ''
		uni.downloadFile({
			url: getOtherIncomeVoucherUrl(key),
			header: token ? { 'X-Token': token } : {},
			success: (res) => {
				const headers = (res && res.header) || {}
				const ct = String(headers['Content-Type'] || headers['content-type'] || '').toLowerCase()
				if (res.statusCode === 200 && res.tempFilePath && (!ct || ct.indexOf('image/') === 0)) {
					setVoucherState(key, { status: 'loaded', path: res.tempFilePath })
					return
				}
				setVoucherState(key, { status: 'error', path: '' })
			},
			fail: () => {
				setVoucherState(key, { status: 'error', path: '' })
			}
		})
	}

	function markVoucherError(key) {
		if (!key) return
		setVoucherState(key, { status: 'error', path: '' })
	}

	function previewRecordVouchers(keys, currentKey) {
		if (!Array.isArray(keys) || keys.length === 0) return
		const urls = []
		let currentUrl = ''
		keys.forEach((k) => {
			const entry = voucherCache.value[k]
			if (entry && entry.status === 'loaded' && entry.path) {
				urls.push(entry.path)
				if (k === currentKey) {
					currentUrl = entry.path
				}
			}
		})
		if (urls.length === 0) return
		uni.previewImage({
			urls,
			current: currentUrl || urls[0]
		})
	}

	function chooseAndUploadVoucher() {
		if (uploadingVoucher.value) return
		const remain = MAX_VOUCHERS - form.value.voucherUrls.length
		if (remain <= 0) {
			return toolTip.message(`最多上传${MAX_VOUCHERS}张凭证图片`)
		}
		uni.chooseImage({
			count: remain,
			sizeType: ['compressed'],
			sourceType: ['album', 'camera'],
			success: async (res) => {
				const paths = (res && res.tempFilePaths) || []
				if (paths.length === 0) return
				uploadingVoucher.value = true
				for (let i = 0; i < paths.length; i++) {
					if (form.value.voucherUrls.length >= MAX_VOUCHERS) break
					await uploadSingleVoucher(paths[i])
				}
				uploadingVoucher.value = false
			}
		})
	}

	function uploadSingleVoucher(filePath) {
		return new Promise((resolve) => {
			const token = uni.getStorageSync('token') || ''
			uni.uploadFile({
				url: getOtherIncomeUploadUrl(),
				filePath,
				name: 'file',
				header: token ? { 'X-Token': token } : {},
				success: (res) => {
					let parsed = null
					try {
						parsed = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
					} catch (e) {
						parsed = null
					}
					if (!parsed || typeof parsed !== 'object') {
						toolTip.message('图片上传失败，请重试')
						return resolve()
					}
					if (parsed.code == 401) {
						toolTip.message('登录超时，请重新登录')
						setTimeout(() => {
							uni.reLaunch({ url: '/pages/login/login' })
						}, 1200)
						return resolve()
					}
					const key = parsed.data && parsed.data.voucherKey
					if (parsed.code === 0 && key) {
						setVoucherState(key, { status: 'loaded', path: filePath })
						if (!form.value.voucherUrls.includes(key) && form.value.voucherUrls.length < MAX_VOUCHERS) {
							form.value.voucherUrls = form.value.voucherUrls.concat([key])
						}
					} else {
						toolTip.message(parsed.msg || parsed.message || '图片上传失败')
					}
					resolve()
				},
				fail: () => {
					toolTip.message('网络异常，图片上传失败')
					resolve()
				}
			})
		})
	}

	function removeFormVoucher(idx) {
		const next = form.value.voucherUrls.slice()
		next.splice(idx, 1)
		form.value.voucherUrls = next
	}

	function onSearch() {
		fetchList(true)
	}

	function clearSearch() {
		keyword.value = ''
		fetchList(true)
	}

	function loadMore() {
		if (loading.value || !hasMore.value) return
		page.value += 1
		fetchList(false)
	}

	function setClockFromString(clockStr) {
		const parts = String(clockStr || '00:00:00').split(':')
		const h = Math.min(23, Math.max(0, parseInt(parts[0], 10) || 0))
		const m = Math.min(59, Math.max(0, parseInt(parts[1], 10) || 0))
		const s = Math.min(59, Math.max(0, parseInt(parts[2], 10) || 0))
		clockIndex.value = [h, m, s]
		form.value.clockPart = `${pad2(h)}:${pad2(m)}:${pad2(s)}`
	}

	function resolveDefaultDatePart() {
		const today = todayDate.value || dayjs().format('YYYY-MM-DD')
		if (!canEditHistory.value) {
			return today
		}
		const sDay = String(sdate.value || '').slice(0, 10)
		const eDay = String(edate.value || '').slice(0, 10)
		if (sDay && eDay && today >= sDay && today <= eDay) {
			return today
		}
		if (eDay && eDay <= today) {
			return eDay
		}
		return today
	}

	function openForm(item) {
		if (!todayDate.value) {
			todayDate.value = dayjs().format('YYYY-MM-DD')
		}
		if (item && item.id) {
			if (!item.canEdit) {
				return toolTip.message('管家仅可修改当天的数据，历史数据请联系管理员')
			}
			editingId.value = item.id
			const full = String(item.incomeTime || '')
			const datePart = full.length >= 10 ? full.slice(0, 10) : resolveDefaultDatePart()
			const clockPart = full.length >= 19 ? full.slice(11, 19) : dayjs().format('HH:mm:ss')
			const vouchers = Array.isArray(item.voucherUrls) ? item.voucherUrls.slice() : []
			form.value = {
				amount: formatMoney(item.amount),
				payMethod: item.payMethod || '',
				itemName: item.itemName || '',
				storeAddrId: item.storeAddrId || '',
				datePart: canEditHistory.value ? datePart : todayDate.value,
				clockPart,
				remark: item.remark || '',
				voucherUrls: vouchers
			}
			vouchers.forEach((k) => ensureVoucherLoaded(k, false))
			setClockFromString(clockPart)
			syncDefaultFormStore(item.storeAddrId)
		} else {
			editingId.value = null
			const nowClock = dayjs().format('HH:mm:ss')
			form.value = {
				amount: '',
				payMethod: '',
				itemName: '',
				storeAddrId: '',
				datePart: resolveDefaultDatePart(),
				clockPart: nowClock,
				remark: '',
				voucherUrls: []
			}
			setClockFromString(nowClock)
			syncDefaultFormStore()
		}
		if (formPopup.value) {
			formPopup.value.open()
		}
	}

	function closeForm() {
		if (formPopup.value) {
			formPopup.value.close()
		}
	}

	function onStorePickerChange(e) {
		const idx = Number(e && e.detail ? e.detail.value : 0)
		storePickerIndex.value = idx
		const picked = storeOptions.value[idx]
		form.value.storeAddrId = picked ? picked.storeAddrId : ''
	}

	function onDateChange(e) {
		if (!canEditHistory.value) return
		const val = (e && e.detail && e.detail.value) || ''
		if (val) {
			form.value.datePart = val
		}
	}

	function onClockChange(e) {
		const arr = (e && e.detail && e.detail.value) || [0, 0, 0]
		const h = Number(arr[0]) || 0
		const m = Number(arr[1]) || 0
		const s = Number(arr[2]) || 0
		clockIndex.value = [h, m, s]
		form.value.clockPart = `${pad2(h)}:${pad2(m)}:${pad2(s)}`
	}

	function handleSubmit(keepOpen) {
		if (submitting.value) return
		if (uploadingVoucher.value) {
			return toolTip.message('请等待凭证图片上传完成')
		}

		const amountLabel = isRefundMode.value ? '退费金额' : '收款金额'
		const amountStr = String(form.value.amount || '').trim()
		const amountNum = Number(amountStr)
		if (!amountStr || Number.isNaN(amountNum) || amountNum <= 0) {
			return toolTip.message(`请输入大于 0 的${amountLabel}`)
		}
		if (!/^\d+(\.\d{1,2})?$/.test(amountStr)) {
			return toolTip.message(`${amountLabel}最多保留两位小数`)
		}
		const payMethod = String(form.value.payMethod || '').trim()
		if (!payMethod) {
			return toolTip.message(isRefundMode.value ? '请填写退费方式' : '请填写收款方式')
		}
		const itemName = String(form.value.itemName || '').trim()
		if (!itemName) {
			return toolTip.message(isRefundMode.value ? '请填写退费项目' : '请填写收入项目')
		}
		const targetStoreId = form.value.storeAddrId
		if (!targetStoreId) {
			return toolTip.message('请选择归属门店')
		}

		const finalDatePart = canEditHistory.value ? form.value.datePart : todayDate.value
		const incomeTime = `${finalDatePart} ${form.value.clockPart}`
		const payload = {
			recordType: recordType.value,
			storeAddrId: Number(targetStoreId),
			amount: amountStr,
			payMethod,
			itemName,
			incomeTime,
			remark: String(form.value.remark || '').trim(),
			voucherUrls: form.value.voucherUrls.slice()
		}

		submitting.value = true
		const req = editingId.value
			? updateOtherIncome({ ...payload, id: editingId.value })
			: saveOtherIncome(payload)

		const sDay = String(sdate.value || '').slice(0, 10)
		const eDay = String(edate.value || '').slice(0, 10)
		const inCurrentRange = !sDay || !eDay || (finalDatePart >= sDay && finalDatePart <= eDay)

		req
			.then(() => {
				submitting.value = false
				uni.$emit('otherIncomeDirty')
				fetchList(true)
				if (keepOpen && !editingId.value) {
					toolTip.success(inCurrentRange ? '已保存，可继续记下一笔' : `已记入 ${finalDatePart}，可继续录入`)
					const nowClock = dayjs().format('HH:mm:ss')
					form.value.amount = ''
					form.value.payMethod = ''
					form.value.itemName = ''
					form.value.remark = ''
					form.value.voucherUrls = []
					setClockFromString(nowClock)
				} else {
					const okMsg = editingId.value
						? '修改成功'
						: (inCurrentRange ? '记账成功' : `已记入 ${finalDatePart}`)
					toolTip.success(okMsg)
					closeForm()
				}
			})
			.catch(() => {
				submitting.value = false
			})
	}

	function confirmDelete(item) {
		if (!item.canEdit) {
			return toolTip.message('管家仅可删除当天的数据，历史数据请联系管理员')
		}
		const isRef = isRefundMode.value
		uni.showModal({
			title: isRef ? '确认删除该笔退费记录？' : '确认删除该笔其他收入？',
			content: isRef
				? '删除后将同步恢复总营业额，并保留操作日志。'
				: '删除后将同步从总营业额中扣减，并保留操作日志。',
			confirmColor: '#E53935',
			success: (res) => {
				if (!res.confirm) return
				deleteOtherIncome({ id: item.id })
					.then(() => {
						toolTip.success('已删除')
						uni.$emit('otherIncomeDirty')
						fetchList(true)
					})
					.catch(() => {})
			}
		})
	}

	function openLogs(item) {
		const seq = ++logsReqSeq
		activeLogRecord.value = item
		logsList.value = []
		logsError.value = ''
		logsLoading.value = true
		if (logsPopup.value) {
			logsPopup.value.open()
		}

		getOtherIncomeLogs(item.id, false)
			.then((res) => {
				if (seq !== logsReqSeq) return
				logsLoading.value = false
				const raw = Array.isArray(res) ? res : (res && Array.isArray(res.list) ? res.list : [])
				logsList.value = raw.map((row) => {
					const summary = String((row && row.changeSummary) || '').trim()
					const lines = summary ? summary.split('；').filter(Boolean) : ['更新了记录内容']
					return {
						...row,
						actionLabel: row && row.actionType === 'DELETE' ? '删除' : '修改',
						summaryLines: lines
					}
				})
			})
			.catch((err) => {
				if (seq !== logsReqSeq) return
				logsLoading.value = false
				logsError.value = (err && (err.msg || err.message)) || '修改记录加载失败'
			})
	}

	function closeLogs() {
		if (logsPopup.value) {
			logsPopup.value.close()
		}
	}
</script>

<style>
	page {
		background: #F5F5F5;
	}
</style>

<style lang="less" scoped>
	.other-page {
		padding: 24rpx 24rpx 160rpx;
	}

	.header-card {
		background: #FFFFFF;
		border-radius: 22rpx;
		padding: 28rpx 26rpx 24rpx;
		margin-bottom: 20rpx;
	}

	.summary-top {
		display: flex;
		align-items: center;
		justify-content: space-between;
		gap: 16rpx;
	}

	.summary-left {
		min-width: 0;
		flex: 1;
	}

	.summary-meta {
		font-size: 24rpx;
		color: #888;
	}

	.summary-amount-row {
		display: flex;
		align-items: baseline;
		margin-top: 10rpx;
	}

	.summary-num {
		font-size: 46rpx;
		font-weight: bold;
		color: #222;
		line-height: 1.1;
	}

	.summary-num-refund {
		color: #E53935;
	}

	.summary-unit {
		font-size: 24rpx;
		color: #666;
		margin-left: 6rpx;
	}

	.summary-count {
		font-size: 23rpx;
		color: #999;
		margin-left: 16rpx;
	}

	.btn-add-soft {
		flex-shrink: 0;
		background: #FFF2EC;
		color: #E95624;
		font-size: 24rpx;
		font-weight: 600;
		padding: 14rpx 26rpx;
		border-radius: 999rpx;
	}

	.btn-add-soft-refund {
		background: #FFF1F0;
		color: #E53935;
	}

	.search-bar {
		display: flex;
		align-items: center;
		background: #F5F6F8;
		border-radius: 999rpx;
		padding: 12rpx 18rpx 12rpx 24rpx;
		margin-top: 24rpx;
	}

	.search-input {
		flex: 1;
		font-size: 25rpx;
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

	.state-box {
		background: #FFFFFF;
		border-radius: 22rpx;
		padding: 100rpx 32rpx;
		text-align: center;
		font-size: 26rpx;
		color: #999;
	}

	.empty-add-link {
		margin-top: 18rpx;
		font-size: 25rpx;
		color: #E95624;
	}

	.empty-add-link-refund {
		color: #E53935;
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

	.income-card {
		background: #FFFFFF;
		border-radius: 22rpx;
		padding: 28rpx;
		margin-bottom: 18rpx;
	}

	.row-top {
		display: flex;
		align-items: flex-start;
		justify-content: space-between;
		gap: 18rpx;
	}

	.top-left {
		flex: 1;
		min-width: 0;
	}

	.title-line {
		display: flex;
		align-items: center;
		flex-wrap: wrap;
		gap: 10rpx;
	}

	.seq-badge {
		flex-shrink: 0;
		font-size: 20rpx;
		font-weight: 600;
		color: #E95624;
		background: #FFF3EE;
		padding: 4rpx 12rpx;
		border-radius: 8rpx;
		line-height: 1.3;
	}

	.seq-badge-refund {
		color: #E53935;
		background: #FFF1F0;
	}

	.item-title {
		font-size: 30rpx;
		font-weight: bold;
		color: #222;
		line-height: 1.35;
		word-break: break-all;
	}

	.meta-tags {
		display: flex;
		align-items: center;
		flex-wrap: wrap;
		gap: 12rpx;
		margin-top: 12rpx;
	}

	.pay-tag {
		font-size: 22rpx;
		color: #E95624;
		background: #FFF3EE;
		padding: 5rpx 16rpx;
		border-radius: 10rpx;
		font-weight: 500;
	}

	.pay-tag-refund {
		color: #E53935;
		background: #FFF1F0;
	}

	.store-tag {
		font-size: 23rpx;
		color: #888;
	}

	.amount-box {
		flex-shrink: 0;
		display: flex;
		align-items: baseline;
	}

	.amount-val {
		font-size: 34rpx;
		font-weight: bold;
		color: #222;
	}

	.amount-val-refund {
		color: #E53935;
	}

	.amount-unit {
		font-size: 22rpx;
		color: #666;
		margin-left: 4rpx;
	}

	.remark-box {
		margin-top: 18rpx;
		background: #F7F8FA;
		border-radius: 14rpx;
		padding: 16rpx 20rpx;
		font-size: 24rpx;
		color: #666;
		line-height: 1.5;
		word-break: break-all;
	}

	/* 卡片上的凭证缩略图 */
	.voucher-strip {
		display: flex;
		align-items: center;
		flex-wrap: wrap;
		gap: 14rpx;
		margin-top: 18rpx;
	}

	.voucher-card-tile {
		width: 112rpx;
		height: 112rpx;
		border-radius: 12rpx;
		overflow: hidden;
		background: #F5F6F8;
	}

	.voucher-thumb {
		width: 100%;
		height: 100%;
		display: block;
	}

	.voucher-placeholder {
		width: 100%;
		height: 100%;
		display: flex;
		align-items: center;
		justify-content: center;
		font-size: 20rpx;
		color: #999;
		background: #F5F6F8;
	}

	.voucher-error {
		color: #E95624;
	}

	.row-footer {
		display: flex;
		align-items: center;
		justify-content: space-between;
		gap: 16rpx;
		margin-top: 20rpx;
		padding-top: 18rpx;
		border-top: 1rpx solid #F4F4F4;
	}

	.time-text {
		font-size: 22rpx;
		color: #999;
		flex: 1;
		min-width: 0;
	}

	.op-actions {
		display: flex;
		align-items: center;
		gap: 24rpx;
		flex-shrink: 0;
		font-size: 24rpx;
	}

	.op-logs {
		color: #E95624;
	}

	.op-edit {
		color: #555;
	}

	.op-del {
		color: #E53935;
	}

	.op-locked {
		font-size: 22rpx;
		color: #B5B9C0;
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

	/* 底部吸底按钮 */
	.bottom-bar {
		position: fixed;
		left: 0;
		right: 0;
		bottom: 0;
		background: #FFFFFF;
		border-top: 1rpx solid #EFEFEF;
		padding: 20rpx 30rpx calc(22rpx + env(safe-area-inset-bottom));
		z-index: 10;
	}

	.btn-add-main {
		background: #E95624;
		color: #FFFFFF;
		text-align: center;
		padding: 24rpx 0;
		border-radius: 999rpx;
		font-size: 29rpx;
		font-weight: 600;
	}

	.btn-add-main-refund {
		background: #E53935;
	}

	/* 弹窗公共结构 */
	.sheet-wrap {
		background: #F5F6F8;
		max-height: 88vh;
		display: flex;
		flex-direction: column;
	}

	.sheet-header {
		background: #FFFFFF;
		display: flex;
		align-items: center;
		justify-content: space-between;
		padding: 28rpx 32rpx;
		border-bottom: 1rpx solid #F0F0F0;
	}

	.sheet-side {
		width: 48rpx;
	}

	.sheet-close {
		display: flex;
		justify-content: flex-end;
	}

	.sheet-title {
		font-size: 31rpx;
		font-weight: bold;
		color: #222;
	}

	.sheet-body {
		max-height: 66vh;
		padding: 24rpx 28rpx;
		box-sizing: border-box;
	}

	.form-card {
		background: #FFFFFF;
		border-radius: 24rpx;
		margin-bottom: 22rpx;
	}

	.amount-card {
		padding: 28rpx 30rpx;
	}

	.amount-label {
		font-size: 24rpx;
		color: #888;
	}

	.amount-input-row {
		display: flex;
		align-items: baseline;
		margin-top: 14rpx;
		padding-bottom: 10rpx;
		border-bottom: 1rpx solid #F0F0F0;
	}

	.currency-sign {
		font-size: 42rpx;
		font-weight: bold;
		color: #E95624;
		margin-right: 12rpx;
	}

	.currency-sign-refund {
		color: #E53935;
	}

	.amount-input {
		flex: 1;
		font-size: 56rpx;
		font-weight: bold;
		color: #222;
		height: 76rpx;
		line-height: 76rpx;
	}

	.group-card {
		padding: 0 30rpx;
	}

	.form-row {
		display: flex;
		align-items: center;
		justify-content: space-between;
		padding: 26rpx 0;
		border-bottom: 1rpx solid #F3F4F6;
		gap: 20rpx;
	}

	.form-label {
		font-size: 27rpx;
		font-weight: 500;
		color: #333;
		flex-shrink: 0;
	}

	.form-input {
		flex: 1;
		text-align: right;
		font-size: 27rpx;
		color: #222;
	}

	.form-static {
		flex: 1;
		text-align: right;
		font-size: 27rpx;
		color: #666;
	}

	.form-picker {
		flex: 1;
	}

	.picker-val {
		display: flex;
		align-items: center;
		justify-content: flex-end;
		gap: 8rpx;
		font-size: 27rpx;
		color: #222;
	}

	.placeholder-text {
		color: #B5B9C0;
	}

	.form-row-time {
		padding: 26rpx 0 28rpx;
	}

	.time-row-head {
		display: flex;
		align-items: center;
		justify-content: space-between;
		margin-bottom: 18rpx;
	}

	.time-hint {
		font-size: 22rpx;
		color: #999;
	}

	.time-pickers {
		display: flex;
		align-items: center;
		gap: 18rpx;
	}

	.time-picker-box {
		flex: 1;
	}

	.time-pill {
		display: flex;
		align-items: center;
		justify-content: space-between;
		background: #F6F7F9;
		border-radius: 16rpx;
		padding: 18rpx 22rpx;
	}

	.time-pill-locked {
		background: #F3F4F6;
	}

	.time-pill-text {
		font-size: 26rpx;
		color: #222;
		font-weight: 500;
	}

	.time-pill-arrow {
		font-size: 18rpx;
		color: #999;
	}

	.time-pill-lock {
		font-size: 20rpx;
		color: #999;
	}

	.remark-card {
		padding: 24rpx 30rpx 28rpx;
		margin-bottom: 8rpx;
	}

	.remark-head {
		display: flex;
		align-items: baseline;
		margin-bottom: 14rpx;
	}

	.optional-tag {
		font-size: 22rpx;
		color: #AAAAAA;
		margin-left: 4rpx;
	}

	.remark-textarea {
		width: 100%;
		height: 132rpx;
		background: #F6F7F9;
		border-radius: 16rpx;
		padding: 18rpx 22rpx;
		font-size: 26rpx;
		color: #222;
		box-sizing: border-box;
	}

	/* 表单内凭证图片上传区 */
	.voucher-upload-section {
		margin-top: 24rpx;
		padding-top: 22rpx;
		border-top: 1rpx solid #F3F4F6;
	}

	.voucher-head {
		display: flex;
		align-items: center;
		justify-content: space-between;
		margin-bottom: 16rpx;
	}

	.voucher-head-left {
		display: flex;
		align-items: baseline;
	}

	.voucher-count {
		font-size: 22rpx;
		color: #999;
	}

	.voucher-grid {
		display: flex;
		flex-wrap: wrap;
		gap: 18rpx;
	}

	.voucher-item {
		position: relative;
		width: 144rpx;
		height: 144rpx;
		border-radius: 16rpx;
		overflow: visible;
	}

	.voucher-img {
		width: 144rpx;
		height: 144rpx;
		border-radius: 16rpx;
		display: block;
		background: #F5F6F8;
	}

	.voucher-img-fallback {
		width: 144rpx;
		height: 144rpx;
		border-radius: 16rpx;
		background: #F5F6F8;
		display: flex;
		align-items: center;
		justify-content: center;
		font-size: 22rpx;
		color: #999;
	}

	.voucher-del {
		position: absolute;
		top: -12rpx;
		right: -12rpx;
		width: 38rpx;
		height: 38rpx;
		border-radius: 50%;
		background: rgba(0, 0, 0, 0.65);
		color: #FFFFFF;
		font-size: 24rpx;
		display: flex;
		align-items: center;
		justify-content: center;
		line-height: 1;
	}

	.voucher-add-box {
		width: 144rpx;
		height: 144rpx;
		border-radius: 16rpx;
		border: 2rpx dashed #D8DCE3;
		background: #FAFBFC;
		display: flex;
		flex-direction: column;
		align-items: center;
		justify-content: center;
		box-sizing: border-box;
	}

	.voucher-add-plus {
		font-size: 44rpx;
		color: #999;
		line-height: 1;
	}

	.voucher-add-text {
		font-size: 21rpx;
		color: #999;
		margin-top: 8rpx;
	}

	.sheet-footer {
		background: #FFFFFF;
		border-top: 1rpx solid #EFEFEF;
		display: flex;
		align-items: center;
		gap: 20rpx;
		padding: 20rpx 30rpx calc(22rpx + env(safe-area-inset-bottom));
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

	.btn-outline-refund {
		border-color: #E53935;
		color: #E53935;
	}

	.btn-solid-orange {
		flex: 1;
		text-align: center;
		padding: 22rpx 0;
		border-radius: 999rpx;
		background: #E95624;
		color: #FFFFFF;
		font-size: 28rpx;
		font-weight: 600;
	}

	.btn-solid-refund {
		background: #E53935;
	}

	.btn-solid-gray {
		padding: 22rpx 46rpx;
		border-radius: 999rpx;
		background: #F3F4F6;
		color: #555;
		font-size: 28rpx;
		text-align: center;
	}

	.btn-disabled {
		opacity: 0.45;
	}

	/* 修改记录弹窗 */
	.logs-sub {
		background: #FFFFFF;
		padding: 0 32rpx 20rpx;
		font-size: 24rpx;
		color: #888;
		border-bottom: 1rpx solid #F0F0F0;
	}

	.logs-body {
		max-height: 58vh;
		padding: 24rpx 28rpx calc(28rpx + env(safe-area-inset-bottom));
		box-sizing: border-box;
	}

	.logs-state {
		text-align: center;
		padding: 72rpx 20rpx;
		font-size: 26rpx;
		color: #999;
	}

	.log-card {
		background: #FFFFFF;
		border-radius: 20rpx;
		padding: 24rpx 26rpx;
		margin-bottom: 18rpx;
	}

	.log-head {
		display: flex;
		align-items: center;
		justify-content: space-between;
		gap: 12rpx;
		padding-bottom: 14rpx;
		border-bottom: 1rpx solid #F4F4F4;
	}

	.log-who {
		display: flex;
		align-items: center;
		gap: 10rpx;
	}

	.log-operator {
		font-size: 26rpx;
		font-weight: 600;
		color: #222;
	}

	.log-action-tag {
		font-size: 20rpx;
		color: #E95624;
		background: #FFF3EE;
		padding: 3rpx 12rpx;
		border-radius: 8rpx;
	}

	.log-time {
		font-size: 22rpx;
		color: #999;
	}

	.log-lines {
		margin-top: 14rpx;
	}

	.log-line {
		font-size: 24rpx;
		color: #555;
		line-height: 1.65;
		word-break: break-all;
	}
</style>
