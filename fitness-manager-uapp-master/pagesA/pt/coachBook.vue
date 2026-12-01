<template>
	<view class="coach-book-page">
		<view class="book-form">
			<!-- 1. 授课教练 -->
			<view @click="openCoachPopup">
				<formItem label="授课教练" layout="left" :colon="false">
					<view class="field-value flx">
						<text :class="selectedCoach ? 'val-text' : 'placeholder-text'">
							{{ selectedCoach ? selectedCoach.coachName : '请选择授课教练' }}
						</text>
						<uv-icon name="arrow-right" color="#999" size="14"></uv-icon>
					</view>
				</formItem>
			</view>

			<!-- 2. 选择会员 -->
			<view @click="openMemberPopup">
				<formItem label="选择会员" layout="left" :colon="false">
					<view class="field-value flx">
						<text :class="selectedMember ? 'val-text' : 'placeholder-text'">
							{{ selectedMember ? formatMemberDisplay(selectedMember) : '请选择会员' }}
						</text>
						<uv-icon name="arrow-right" color="#999" size="14"></uv-icon>
					</view>
				</formItem>
			</view>

			<!-- 3. 私教课程 -->
			<view @click="openProductPopup">
				<formItem label="私教课程" layout="left" :colon="false">
					<view class="field-value flx">
						<text :class="selectedProduct ? 'val-text' : 'placeholder-text'">
							{{ selectedProduct ? formatProductDisplay(selectedProduct) : '请选择私教课程' }}
						</text>
						<uv-icon name="arrow-right" color="#999" size="14"></uv-icon>
					</view>
				</formItem>
			</view>

			<!-- 4. 上课门店 -->
			<view @click="openStorePopup">
				<formItem label="上课门店" layout="left" :colon="false">
					<view class="field-value flx">
						<text :class="selectedStore ? 'val-text' : 'placeholder-text'">
							{{ selectedStore ? selectedStore.storeName : '请选择上课门店' }}
						</text>
						<uv-icon name="arrow-right" color="#999" size="14"></uv-icon>
					</view>
				</formItem>
			</view>

			<!-- 5. 预约日期 -->
			<picker mode="date" :value="appointmentDate" :start="todayStr" @change="onDateChange">
				<formItem label="预约日期" layout="left" :colon="false">
					<view class="field-value flx">
						<text class="val-text">{{ appointmentDate }}</text>
						<uv-icon name="arrow-right" color="#999" size="14"></uv-icon>
					</view>
				</formItem>
			</picker>

			<!-- 6. 上课时间 -->
			<formItem label="上课时间" layout="top" :colon="false" :border="false">
				<view v-if="!canQuerySlots" class="slot-tip">
					请先选择授课教练、私教课程和上课门店
				</view>
				<view v-else-if="slotLoading" class="slot-tip">
					正在查询可约时段...
				</view>
				<view v-else-if="slotError" class="slot-tip slot-error">
					<view>{{ slotError }}</view>
					<view class="slot-retry" @click="loadAvailableSlots">重新查询</view>
				</view>
				<view v-else-if="slotList.length === 0" class="slot-tip">
					该日期暂无可约时段（可能未排班、已约满或已过最晚预约时间），请切换日期重试
				</view>
				<view v-else class="slot-grid">
					<view
						class="slot-item"
						v-for="(slot, idx) in slotList"
						:key="`${slot.startTime}-${slot.endTime}-${idx}`"
						:class="{ 'slot-active': isSlotSelected(slot) }"
						@click="selectSlot(slot)"
					>
						<view class="slot-time">{{ slot.startTime }}-{{ slot.endTime }}</view>
						<view class="slot-cap" v-if="slot.capacity > 1 && slot.remaining != null">
							余{{ slot.remaining }}名额
						</view>
					</view>
				</view>
			</formItem>
		</view>

		<!-- 底部提交按钮 -->
		<view class="submit-wrap">
			<uv-button
				shape="circle"
				:text="submitting ? '提交中...' : '确定预约'"
				:disabled="submitting"
				color="#E95624"
				@click="handleSubmit"
			/>
		</view>

		<!-- 弹窗1：选择教练 -->
		<uv-popup ref="coachPopup" mode="bottom" round="24">
			<view class="popup-panel">
				<view class="popup-header flx_between">
					<text class="popup-title">选择授课教练</text>
					<uv-icon name="close" color="#666" size="18" @click="coachPopup.close()"></uv-icon>
				</view>
				<scroll-view scroll-y class="popup-scroll">
					<view v-if="coachLoading" class="popup-empty">加载中...</view>
					<view v-else-if="coachError" class="popup-empty">{{ coachError }}</view>
					<view v-else-if="coachList.length === 0" class="popup-empty">暂无可选教练</view>
					<view
						v-else
						class="option-item flx_between"
						v-for="item in coachList"
						:key="item.id"
						:class="{ 'option-active': selectedCoach && selectedCoach.id == item.id }"
						@click="selectCoach(item)"
					>
						<view class="option-main">
							<view class="option-title">{{ item.coachName }}</view>
							<view class="option-sub" v-if="item.mobile || item.storeNames">
								{{ [item.mobile, item.storeNames].filter(Boolean).join(' · ') }}
							</view>
						</view>
						<uv-icon
							v-if="selectedCoach && selectedCoach.id == item.id"
							name="checkbox-mark"
							size="18"
							color="#E95624"
						></uv-icon>
					</view>
				</scroll-view>
			</view>
		</uv-popup>

		<!-- 弹窗2：选择会员（支持搜索 + 默认前20条） -->
		<uv-popup ref="memberPopup" mode="bottom" round="24">
			<view class="popup-panel">
				<view class="popup-header flx_between">
					<text class="popup-title">选择会员</text>
					<uv-icon name="close" color="#666" size="18" @click="memberPopup.close()"></uv-icon>
				</view>
				<view class="popup-search flx">
					<input
						type="text"
						class="search-input"
						v-model="memberKeyword"
						placeholder="输入会员姓名或手机号搜索"
						confirm-type="search"
						@input="onMemberKeywordInput"
						@confirm="loadMemberOptions"
					/>
					<text v-if="memberKeyword" class="search-clear" @click="clearMemberKeyword">清除</text>
				</view>
				<scroll-view scroll-y class="popup-scroll">
					<view v-if="memberLoading" class="popup-empty">加载中...</view>
					<view v-else-if="memberError" class="popup-empty">{{ memberError }}</view>
					<view v-else-if="memberList.length === 0" class="popup-empty">暂无可用课包会员</view>
					<view
						v-else
						class="option-item flx_between"
						v-for="item in memberList"
						:key="item.id"
						:class="{ 'option-active': selectedMember && selectedMember.id == item.id }"
						@click="selectMember(item)"
					>
						<view class="option-main">
							<view class="option-title">
								{{ item.nickname || '未命名会员' }}{{ item.phone ? ' ' + item.phone : '' }}
							</view>
							<view class="option-sub" v-if="item.storeName">{{ item.storeName }}</view>
						</view>
						<uv-icon
							v-if="selectedMember && selectedMember.id == item.id"
							name="checkbox-mark"
							size="18"
							color="#E95624"
						></uv-icon>
					</view>
				</scroll-view>
			</view>
		</uv-popup>

		<!-- 弹窗3：选择私教课程 -->
		<uv-popup ref="productPopup" mode="bottom" round="24">
			<view class="popup-panel">
				<view class="popup-header flx_between">
					<text class="popup-title">选择私教课程</text>
					<uv-icon name="close" color="#666" size="18" @click="productPopup.close()"></uv-icon>
				</view>
				<scroll-view scroll-y class="popup-scroll">
					<view v-if="productLoading" class="popup-empty">加载中...</view>
					<view v-else-if="productError" class="popup-empty">{{ productError }}</view>
					<view v-else-if="productList.length === 0" class="popup-empty">该会员暂无与当前教练匹配的可用课程</view>
					<view
						v-else
						class="option-item flx_between"
						v-for="item in productList"
						:key="item.id"
						:class="{ 'option-active': selectedProduct && selectedProduct.id == item.id }"
						@click="selectProduct(item)"
					>
						<view class="option-main">
							<view class="option-title">{{ item.productName }}</view>
							<view class="option-sub">{{ formatProductSub(item) }}</view>
						</view>
						<uv-icon
							v-if="selectedProduct && selectedProduct.id == item.id"
							name="checkbox-mark"
							size="18"
							color="#E95624"
						></uv-icon>
					</view>
				</scroll-view>
			</view>
		</uv-popup>

		<!-- 弹窗4：选择上课门店 -->
		<uv-popup ref="storePopup" mode="bottom" round="24">
			<view class="popup-panel">
				<view class="popup-header flx_between">
					<text class="popup-title">选择上课门店</text>
					<uv-icon name="close" color="#666" size="18" @click="storePopup.close()"></uv-icon>
				</view>
				<scroll-view scroll-y class="popup-scroll">
					<view v-if="storeLoading" class="popup-empty">加载中...</view>
					<view v-else-if="storeError" class="popup-empty">{{ storeError }}</view>
					<view v-else-if="bookingStoreList.length === 0" class="popup-empty">暂无可约门店</view>
					<view
						v-else
						class="option-item flx_between"
						v-for="item in bookingStoreList"
						:key="item.storeId"
						:class="{ 'option-active': selectedStore && selectedStore.storeId == item.storeId }"
						@click="selectStore(item)"
					>
						<view class="option-main">
							<view class="option-title">{{ item.storeName }}</view>
						</view>
						<uv-icon
							v-if="selectedStore && selectedStore.storeId == item.storeId"
							name="checkbox-mark"
							size="18"
							color="#E95624"
						></uv-icon>
					</view>
				</scroll-view>
			</view>
		</uv-popup>
	</view>
</template>

<script setup>
	import { computed, ref } from 'vue'
	import dayjs from 'dayjs'
	import { onLoad, onUnload } from '@dcloudio/uni-app'
	import {
		getPrivateCoaches,
		getPtMemberOptions,
		getPtProductOptions,
		getPtBookingStores,
		getPtAvailableSlots,
		submitCoachBook
	} from '@/http/api.js'
	import toolTip from '@/util/toast.js'

	const todayStr = dayjs().format('YYYY-MM-DD')

	const initialStoreAddrId = ref('')

	const coachPopup = ref()
	const memberPopup = ref()
	const productPopup = ref()
	const storePopup = ref()

	// 1. 教练
	const coachList = ref([])
	const coachLoading = ref(false)
	const coachError = ref('')
	const selectedCoach = ref(null)

	// 2. 会员
	const memberKeyword = ref('')
	const memberList = ref([])
	const memberLoading = ref(false)
	const memberError = ref('')
	const selectedMember = ref(null)

	// 3. 课程
	const productList = ref([])
	const productLoading = ref(false)
	const productError = ref('')
	const selectedProduct = ref(null)

	// 4. 门店
	const bookingStoreList = ref([])
	const storeLoading = ref(false)
	const storeError = ref('')
	const selectedStore = ref(null)

	// 5. 日期
	const appointmentDate = ref(todayStr)

	// 6. 时段
	const slotList = ref([])
	const slotLoading = ref(false)
	const slotError = ref('')
	const selectedSlot = ref(null)

	// 提交中
	const submitting = ref(false)

	let memberSearchTimer = null
	let memberReqSeq = 0
	let productReqSeq = 0
	let storeReqSeq = 0
	let slotReqSeq = 0

	const canQuerySlots = computed(() => {
		return !!(selectedCoach.value && selectedProduct.value && selectedStore.value && appointmentDate.value)
	})

	function safeDecode(val) {
		if (!val) return ''
		try {
			return decodeURIComponent(val)
		} catch (e) {
			return String(val)
		}
	}

	onLoad((options) => {
		const op = options || {}
		initialStoreAddrId.value = safeDecode(op.storeAddrId)
		loadCoaches()
	})

	onUnload(() => {
		if (memberSearchTimer) {
			clearTimeout(memberSearchTimer)
			memberSearchTimer = null
		}
	})

	function normalizeList(res) {
		if (Array.isArray(res)) return res
		if (res && Array.isArray(res.list)) return res.list
		if (res && Array.isArray(res.data)) return res.data
		return []
	}

	function extractErrMsg(err, fallback) {
		if (!err) return fallback
		return err.msg || err.message || fallback
	}

	function loadCoaches() {
		coachLoading.value = true
		coachError.value = ''
		const params = {}
		if (initialStoreAddrId.value) {
			params.storeId = initialStoreAddrId.value
		}
		getPrivateCoaches(params, false)
			.then((res) => {
				coachLoading.value = false
				coachList.value = normalizeList(res)
			})
			.catch((err) => {
				coachLoading.value = false
				coachList.value = []
				coachError.value = extractErrMsg(err, '获取教练列表失败')
			})
	}

	function openCoachPopup() {
		if (coachList.value.length === 0 && !coachLoading.value) {
			loadCoaches()
		}
		if (coachPopup.value) {
			coachPopup.value.open()
		}
	}

	function selectCoach(item) {
		const changed = !selectedCoach.value || String(selectedCoach.value.id) !== String(item.id)
		selectedCoach.value = item
		if (coachPopup.value) {
			coachPopup.value.close()
		}
		if (!changed) return

		// 切换教练后清空下游已选项，并作废在途的下游请求
		++productReqSeq
		++storeReqSeq
		++slotReqSeq

		selectedMember.value = null
		memberKeyword.value = ''
		memberList.value = []

		selectedProduct.value = null
		productList.value = []
		productLoading.value = false
		productError.value = ''

		selectedStore.value = null
		bookingStoreList.value = []
		storeLoading.value = false
		storeError.value = ''

		selectedSlot.value = null
		slotList.value = []
		slotLoading.value = false
		slotError.value = ''

		// 预拉取该教练可用会员（课程等选定会员后再按会员可用课包拉取）
		loadMemberOptions()
	}

	function openMemberPopup() {
		if (!selectedCoach.value) {
			return toolTip.message('请先选择授课教练')
		}
		if (memberPopup.value) {
			memberPopup.value.open()
		}
		if (memberList.value.length === 0 && !memberLoading.value) {
			loadMemberOptions()
		}
	}

	function onMemberKeywordInput() {
		if (memberSearchTimer) clearTimeout(memberSearchTimer)
		memberSearchTimer = setTimeout(() => {
			loadMemberOptions()
		}, 350)
	}

	function clearMemberKeyword() {
		memberKeyword.value = ''
		loadMemberOptions()
	}

	function loadMemberOptions() {
		if (!selectedCoach.value) return
		const seq = ++memberReqSeq
		memberLoading.value = true
		memberError.value = ''

		const params = {
			coachId: selectedCoach.value.id,
			keyword: (memberKeyword.value || '').trim()
		}
		getPtMemberOptions(params, false)
			.then((res) => {
				if (seq !== memberReqSeq) return
				memberLoading.value = false
				memberList.value = normalizeList(res)
			})
			.catch((err) => {
				if (seq !== memberReqSeq) return
				memberLoading.value = false
				memberList.value = []
				memberError.value = extractErrMsg(err, '获取会员列表失败')
			})
	}

	function selectMember(item) {
		const changed = !selectedMember.value || String(selectedMember.value.id) !== String(item.id)
		selectedMember.value = item
		if (memberPopup.value) {
			memberPopup.value.close()
		}
		if (!changed) return

		// 选中会员后重置课程/门店/时段并作废旧的门店/时段请求，再拉取该会员可用课程
		++storeReqSeq
		++slotReqSeq

		selectedProduct.value = null
		productList.value = []
		productError.value = ''

		selectedStore.value = null
		bookingStoreList.value = []
		storeLoading.value = false
		storeError.value = ''

		selectedSlot.value = null
		slotList.value = []
		slotLoading.value = false
		slotError.value = ''

		loadProductOptions()
	}

	function openProductPopup() {
		if (!selectedCoach.value) {
			return toolTip.message('请先选择授课教练')
		}
		if (!selectedMember.value) {
			return toolTip.message('请先选择会员')
		}
		if (productPopup.value) {
			productPopup.value.open()
		}
		if (productList.value.length === 0 && !productLoading.value) {
			loadProductOptions()
		}
	}

	function loadProductOptions() {
		if (!selectedCoach.value || !selectedMember.value) return
		const seq = ++productReqSeq
		productLoading.value = true
		productError.value = ''

		const params = {
			coachId: selectedCoach.value.id,
			memberId: selectedMember.value.id
		}
		getPtProductOptions(params, false)
			.then((res) => {
				if (seq !== productReqSeq) return
				productLoading.value = false
				productList.value = normalizeList(res)
				// 若已选会员且仅有一个可用商品，自动选中并联动拉取上课门店
				if (selectedMember.value && productList.value.length === 1) {
					applySelectedProduct(productList.value[0])
				}
			})
			.catch((err) => {
				if (seq !== productReqSeq) return
				productLoading.value = false
				productList.value = []
				productError.value = extractErrMsg(err, '获取私教课程失败')
			})
	}

	function selectProduct(item) {
		if (productPopup.value) {
			productPopup.value.close()
		}
		applySelectedProduct(item)
	}

	function applySelectedProduct(item) {
		const changed = !selectedProduct.value || String(selectedProduct.value.id) !== String(item.id)
		selectedProduct.value = item
		if (!changed && bookingStoreList.value.length > 0) return

		++slotReqSeq
		selectedStore.value = null
		bookingStoreList.value = []
		storeError.value = ''
		selectedSlot.value = null
		slotList.value = []
		slotLoading.value = false
		slotError.value = ''

		loadBookingStores()
	}

	function openStorePopup() {
		if (!selectedCoach.value) {
			return toolTip.message('请先选择授课教练')
		}
		if (!selectedProduct.value) {
			return toolTip.message('请先选择私教课程')
		}
		if (storePopup.value) {
			storePopup.value.open()
		}
		if (bookingStoreList.value.length === 0 && !storeLoading.value) {
			loadBookingStores()
		}
	}

	function loadBookingStores() {
		if (!selectedCoach.value || !selectedProduct.value) return
		const seq = ++storeReqSeq
		storeLoading.value = true
		storeError.value = ''

		getPtBookingStores(
			{
				coachId: selectedCoach.value.id,
				productId: selectedProduct.value.id
			},
			false
		)
			.then((res) => {
				if (seq !== storeReqSeq) return
				storeLoading.value = false
				const list = normalizeList(res)
				bookingStoreList.value = list

				// 仅返回 1 家门店时自动选中；若首页传入了门店且在候选内，也自动预选
				if (list.length === 1) {
					applySelectedStore(list[0])
				} else if (list.length > 1 && initialStoreAddrId.value) {
					const matched = list.find((s) => String(s.storeId) === String(initialStoreAddrId.value))
					if (matched) {
						applySelectedStore(matched)
					}
				}
			})
			.catch((err) => {
				if (seq !== storeReqSeq) return
				storeLoading.value = false
				bookingStoreList.value = []
				storeError.value = extractErrMsg(err, '获取上课门店失败')
			})
	}

	function selectStore(item) {
		if (storePopup.value) {
			storePopup.value.close()
		}
		applySelectedStore(item)
	}

	function applySelectedStore(item) {
		const changed = !selectedStore.value || String(selectedStore.value.storeId) !== String(item.storeId)
		selectedStore.value = item
		if (!changed && slotList.value.length > 0) return

		selectedSlot.value = null
		loadAvailableSlots()
	}

	function onDateChange(e) {
		const val = e && e.detail ? e.detail.value : ''
		if (!val || val === appointmentDate.value) return
		appointmentDate.value = val
		selectedSlot.value = null
		if (canQuerySlots.value) {
			loadAvailableSlots()
		}
	}

	function loadAvailableSlots() {
		if (!canQuerySlots.value) return
		const seq = ++slotReqSeq
		slotLoading.value = true
		slotError.value = ''
		slotList.value = []
		selectedSlot.value = null

		getPtAvailableSlots(
			{
				coachId: selectedCoach.value.id,
				productId: selectedProduct.value.id,
				storeId: selectedStore.value.storeId,
				date: appointmentDate.value
			},
			false
		)
			.then((res) => {
				if (seq !== slotReqSeq) return
				slotLoading.value = false
				const rawList = normalizeList(res)
				// 仅展示可约时段，兼容 PtAvailableSlotVo { storeId, date, startTime, endTime, capacity, remaining }
				slotList.value = rawList
					.filter((item) => {
						if (!item) return false
						if (item.available === false) return false
						if (item.remaining !== undefined && item.remaining !== null && Number(item.remaining) <= 0) {
							return false
						}
						return !!(item.startTime && item.endTime)
					})
					.map((item) => ({
						storeId: item.storeId,
						date: item.date || appointmentDate.value,
						startTime: String(item.startTime).slice(0, 5),
						endTime: String(item.endTime).slice(0, 5),
						capacity: item.capacity != null ? Number(item.capacity) : 1,
						remaining: item.remaining != null ? Number(item.remaining) : null
					}))
			})
			.catch((err) => {
				if (seq !== slotReqSeq) return
				slotLoading.value = false
				slotList.value = []
				slotError.value = extractErrMsg(err, '查询可约时段失败')
			})
	}

	function isSlotSelected(slot) {
		return (
			selectedSlot.value &&
			selectedSlot.value.startTime === slot.startTime &&
			selectedSlot.value.endTime === slot.endTime
		)
	}

	function selectSlot(slot) {
		selectedSlot.value = slot
	}

	function formatMemberDisplay(item) {
		if (!item) return ''
		return `${item.nickname || '未命名会员'}${item.phone ? ' ' + item.phone : ''}`
	}

	function formatProductSub(item) {
		if (!item) return ''
		const limitText =
			Number(item.lessonLimitType) === 2
				? '包月不限次'
				: `剩余${item.remainingLessons != null ? item.remainingLessons : 0}节`
		const durationText = item.durationMinutes ? `${item.durationMinutes}分钟` : '60分钟'
		return `${limitText} · ${durationText}`
	}

	function formatProductDisplay(item) {
		if (!item) return ''
		return `${item.productName}（${formatProductSub(item)}）`
	}

	function handleSubmit() {
		if (submitting.value) return
		if (!selectedCoach.value) return toolTip.message('请选择授课教练')
		if (!selectedMember.value) return toolTip.message('请选择会员')
		if (!selectedProduct.value) return toolTip.message('请选择私教课程')
		if (!selectedStore.value) return toolTip.message('请选择上课门店')
		if (!appointmentDate.value) return toolTip.message('请选择预约日期')
		if (!selectedSlot.value || !selectedSlot.value.startTime || !selectedSlot.value.endTime) {
			return toolTip.message('请选择上课时间')
		}

		submitting.value = true
		const payload = {
			coachId: selectedCoach.value.id,
			memberId: selectedMember.value.id,
			productId: selectedProduct.value.id,
			storeId: selectedStore.value.storeId,
			appointmentDate: appointmentDate.value,
			startTime: selectedSlot.value.startTime,
			endTime: selectedSlot.value.endTime
		}

		submitCoachBook(payload)
			.then(() => {
				submitting.value = false
				toolTip.success('代预约成功')
				uni.$emit('ptBooked', { appointmentDate: appointmentDate.value })
				setTimeout(() => {
					uni.navigateBack()
				}, 800)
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
	.coach-book-page {
		padding-bottom: 80rpx;
	}

	.book-form {
		background: #FFFFFF;
		padding: 0 30rpx;
		margin: 24rpx 0 40rpx;
	}

	.field-value {
		flex: 1;
		justify-content: flex-end;
		margin-left: 24rpx;
		min-width: 0;
	}

	.val-text {
		font-size: 28rpx;
		color: #333;
		margin-right: 10rpx;
		text-align: right;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}

	.placeholder-text {
		font-size: 28rpx;
		color: #999;
		margin-right: 10rpx;
	}

	.slot-tip {
		font-size: 24rpx;
		color: #999;
		line-height: 1.6;
		padding: 16rpx 0 8rpx;
	}

	.slot-error {
		color: #E53935;
	}

	.slot-retry {
		display: inline-block;
		margin-top: 16rpx;
		padding: 8rpx 28rpx;
		background: #FAEEE8;
		color: #E95624;
		border-radius: 28rpx;
		font-size: 24rpx;
	}

	.slot-grid {
		display: grid;
		grid-template-columns: repeat(3, 1fr);
		gap: 18rpx;
		padding-bottom: 12rpx;
	}

	.slot-item {
		padding: 18rpx 10rpx;
		border-radius: 12rpx;
		background: #F5F5F5;
		border: 2rpx solid transparent;
		text-align: center;
	}

	.slot-active {
		background: #FAEEE8;
		border-color: #E95624;
	}

	.slot-time {
		font-size: 24rpx;
		color: #333;
		font-weight: 500;
	}

	.slot-active .slot-time {
		color: #E95624;
		font-weight: bold;
	}

	.slot-cap {
		font-size: 20rpx;
		color: #999;
		margin-top: 4rpx;
	}

	.slot-active .slot-cap {
		color: #E95624;
	}

	.submit-wrap {
		margin: 60rpx 50rpx 0;
	}

	/* 底部选择弹窗 */
	.popup-panel {
		background: #FFFFFF;
		border-radius: 24rpx 24rpx 0 0;
		padding-bottom: env(safe-area-inset-bottom);
	}

	.popup-header {
		padding: 30rpx 32rpx 24rpx;
		border-bottom: 1rpx solid #EEEEEE;
	}

	.popup-title {
		font-size: 30rpx;
		font-weight: bold;
		color: #222;
	}

	.popup-search {
		margin: 20rpx 30rpx 8rpx;
		padding: 0 24rpx;
		height: 76rpx;
		background: #F5F5F5;
		border-radius: 38rpx;
	}

	.search-input {
		flex: 1;
		font-size: 26rpx;
		color: #333;
	}

	.search-clear {
		font-size: 24rpx;
		color: #E95624;
		margin-left: 16rpx;
		flex-shrink: 0;
	}

	.popup-scroll {
		max-height: 58vh;
		min-height: 240rpx;
	}

	.popup-empty {
		text-align: center;
		color: #999;
		font-size: 26rpx;
		padding: 80rpx 30rpx;
	}

	.option-item {
		margin: 0 32rpx;
		padding: 28rpx 0;
		border-bottom: 1rpx solid #F0F0F0;
	}

	.option-item:last-child {
		border-bottom: none;
	}

	.option-main {
		flex: 1;
		min-width: 0;
		margin-right: 16rpx;
	}

	.option-title {
		font-size: 28rpx;
		color: #222;
	}

	.option-active .option-title {
		color: #E95624;
		font-weight: bold;
	}

	.option-sub {
		font-size: 22rpx;
		color: #999;
		margin-top: 8rpx;
	}
</style>
