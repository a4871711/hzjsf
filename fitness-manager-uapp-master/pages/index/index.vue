<template>
	<jueliHeader>
		<template #left>
			<view class="flx store-trigger" @click="openStorePopup">
				<text class="store-title">{{ store['storeName'] || '全部门店' }}</text>
				<uv-icon v-if="canSwitchStore" name="arrow-down-fill" color="#333" size="14"></uv-icon>
			</view>
		</template>
	</jueliHeader>

	<view class="content">
		<jueliDatePicker
			ref="jueliPicker"
			v-model:date="searchData['sdate']"
			:customList="customList"
			:allowFuture="searchData['cardName'] == 1"
			@change="changeFunc"
			@onCustomChange="customChange"
			:showDate="shouDate"
			:showTime="showTime"
		/>

		<!-- Tab 0: 营业数据 -->
		<view class="statistic-box" v-if="searchData['cardName'] == 0">
			<view class="top-count flx_around">
				<view class="count-item total-click" @click="goOrderDetail('ALL', '全部交易明细')">
					<view class="number big-number">
						<text>{{ formatMoney(overview.totalAmount) }}</text>
						<text class="big-unit">元</text>
					</view>
					<view class="total-sub">总营业额 明细 ›</view>
				</view>
			</view>

			<view class="category-grid">
				<view
					class="category-cell"
					v-for="item in displayCategories"
					:key="item.key"
					@click="goOrderDetail(item.key, item.label + '明细')"
				>
					<view class="cat-amount" :class="{ 'cat-amount-refund': item.isNegative }">{{ formatMoney(item.amount) }}元</view>
					<view class="cat-label">{{ item.label }}</view>
					<view class="cat-count">{{ item.count || 0 }}{{ item.unit || '笔' }} ›</view>
				</view>
			</view>
		</view>

		<!-- Tab 1: 私教预约（极简版） -->
		<view class="pt-box" v-if="searchData['cardName'] == 1">
			<view class="pt-top-bar">
				<view class="pt-stats">
					<view class="pt-stat-item">
						<view class="pt-stat-num">{{ ptTotalCount }}</view>
						<view class="pt-stat-label">总预约</view>
					</view>
					<view class="pt-stat-item">
						<view class="pt-stat-num pt-stat-orange">{{ ptStat.bookedCount || 0 }}</view>
						<view class="pt-stat-label">待上课</view>
					</view>
					<view class="pt-stat-item">
						<view class="pt-stat-num">{{ ptStat.finishedCount || 0 }}</view>
						<view class="pt-stat-label">已签课</view>
					</view>
				</view>
				<view class="pt-book-btn" @click="goCoachBook">+ 帮教练代预约</view>
			</view>

			<view class="pt-list-section">
				<view class="pt-list-header flx_between">
					<text class="pt-list-title">预约记录（{{ ptPageTotal }}条）</text>
					<picker
						mode="selector"
						:range="coachOptions"
						range-key="coachName"
						:value="coachPickerIndex"
						@change="onCoachPickerChange"
					>
						<view class="coach-filter flx">
							<text class="coach-filter-text">{{ selectedCoachName }}</text>
							<text class="coach-filter-arrow">▼</text>
						</view>
					</picker>
				</view>

				<view v-if="ptLoading && ptList.length === 0" class="pt-empty">加载中...</view>
				<view v-else-if="ptNoPerm" class="pt-empty">当前账号暂无私教预约查看权限</view>
				<view v-else-if="ptList.length === 0" class="pt-empty">当前条件下暂无预约记录</view>

				<view v-else class="pt-record-list">
					<view class="pt-record-item" v-for="item in ptList" :key="item.id">
						<view class="pt-row-1 flx_between">
							<text class="pt-time-coach">{{ formatAppointmentHeader(item) }}</text>
							<text class="pt-status" :style="{ color: getPtStatusInfo(item.appointmentStatus).color }">
								{{ getPtStatusInfo(item.appointmentStatus).text }}
							</text>
						</view>
						<view class="pt-row-2">
							{{ item.memberName || '未知会员' }}{{ item.memberMobile ? ' ' + item.memberMobile : '' }} · {{ item.productName || '私教课' }}
						</view>
						<view class="pt-row-3" v-if="item.storeName">{{ item.storeName }}</view>
					</view>

					<view class="pt-load-more" v-if="ptHasMore" @click="loadMorePt">
						{{ ptLoading ? '加载中...' : '加载更多' }}
					</view>
					<view class="pt-no-more" v-else>已显示全部记录</view>
				</view>
			</view>
		</view>

		<!-- Tab 2: 门店会员 -->
		<view class="statistic-box member-tab-box" v-if="searchData['cardName'] == 2">
			<view class="top-count member-top-count flx_around">
				<view class="count-item">
					<view class="number big-number">
						<text>{{ userStatus['all'] || 0 }}</text>
						<text class="big-unit">%</text>
					</view>
					<view class="string">总签约</view>
				</view>
			</view>

			<view class="member-grid">
				<view class="member-cell">
					<view class="cat-amount">{{ userStatus['userCount'] || 0 }}</view>
					<view class="cat-label">总会员量</view>
				</view>
				<view class="member-cell">
					<view class="cat-amount">{{ userStatus['cardCount'] || 0 }}</view>
					<view class="cat-label">在籍会员量</view>
				</view>
				<view class="member-cell">
					<view class="cat-amount">{{ userStatus['cardReNewCount'] || 0 }}</view>
					<view class="cat-label">续费会员量</view>
				</view>
			</view>

			<view class="member-menu-list">
				<view
					class="member-menu-item"
					v-for="entry in visibleMemberEntries"
					:key="entry.key"
					@click="goMemberSubPage(entry.key)"
				>
					<view class="member-menu-icon">
						<uv-icon :name="entry.icon" color="#E95624" size="20"></uv-icon>
					</view>
					<view class="member-menu-info">
						<view class="member-menu-title">{{ entry.title }}</view>
						<view class="member-menu-desc">{{ entry.desc }}</view>
					</view>
					<view
						v-if="entry.badgeText"
						class="member-menu-badge"
						:class="entry.badgeUrgent ? 'member-menu-badge-urgent' : 'member-menu-badge-soft'"
					>
						{{ entry.badgeText }}
					</view>
					<uv-icon name="arrow-right" color="#BBBBBB" size="14"></uv-icon>
				</view>
			</view>
		</view>
	</view>

	<view class="coupon flx_center" @click="goCoupon" v-if="user['type'] != 2 && checkEnv('sys:store:list,sys:sysCoupon:send')">
		<image :src="couponImage" style="width: 40rpx;height: 30rpx;margin-right: 20rpx;"></image>
		<text style="margin-right: auto;">发放优惠券</text>
		<uv-icon name="arrow-right" color="#333" size="14"></uv-icon>
	</view>

	<view class="logout" @click="logout">退出登录</view>

	<uv-popup ref="popup" mode="top" round="26">
		<view class="store-list">
			<jueliHeader />
			<scroll-view scroll-y class="store-scroll">
				<uv-list>
					<uv-list-item v-for="(item, index) in storeList" :key="index">
						<view class="flx_between store-item" @click="selectStore(item)">
							<text :class="{ 'active-store-text': isStoreSelected(item) }">{{ item['storeName'] }}</text>
							<image
								:src="selectImage"
								style="width: 32rpx;height: 24rpx;"
								v-if="isStoreSelected(item)"
							/>
						</view>
					</uv-list-item>
					<view v-if="storeList.length == 0" class="store-empty">暂无数据~</view>
				</uv-list>
			</scroll-view>
		</view>
	</uv-popup>
</template>

<script setup>
	import { computed, ref } from 'vue'
	import couponImage from '../../src-assets/coupon.png'
	import selectImage from '../../src-assets/select.png'
	import dayjs from 'dayjs'
	import { onLoad, onShow, onUnload } from '@dcloudio/uni-app'
	import {
		getStoreList,
		getUserStatistic,
		getManagerOverview,
		getManagerMemberSummary,
		getPrivateAppointmentList,
		getPrivateCoaches
	} from '@/http/api.js'
	import { checkEnv } from '../../util/jueli'

	const DEFAULT_CATEGORIES = [
		{ key: 'self_card', label: '自助购卡', amount: '0.00', count: 0, unit: '笔' },
		{ key: 'auto_renew', label: '自动续费', amount: '0.00', count: 0, unit: '笔' },
		{ key: 'meituan', label: '美团核销', amount: '0.00', count: 0, unit: '张' },
		{ key: 'douyin', label: '抖音核销', amount: '0.00', count: 0, unit: '张' },
		{ key: 'pt', label: '私教收入', amount: '0.00', count: 0, unit: '笔' },
		{ key: 'vip_card', label: 'VIP权益卡', amount: '0.00', count: 0, unit: '张' },
		{ key: 'vip_transfer', label: '转让手续费', amount: '0.00', count: 0, unit: '笔' },
		{ key: 'pause_fee', label: '请假/停卡费', amount: '0.00', count: 0, unit: '笔' },
		{ key: 'coupon_pack', label: '优惠券包', amount: '0.00', count: 0, unit: '笔' },
		{ key: 'other_income', label: '其他收入', amount: '0.00', count: 0, unit: '笔' },
		{ key: 'other_refund', label: '退费', amount: '0.00', count: 0, unit: '笔' }
	]

	const user = ref(uni.getStorageSync('user') || {})
	// 与后端 StoreScopeHelper 严格一致：仅 userId == 1 为无 storeAddrIds 限制的超管；多店总部账号靠 storeList.length > 1 判定
	const isSuperAdmin = computed(() => {
		const u = user.value || {}
		return Number(u.userId) === 1
	})

	const jueliPicker = ref()
	const popup = ref()
	const shouDate = ref(true)
	const showTime = ref(true)
	const storeReady = ref(false)
	const needRefreshPtOnShow = ref(false)

	const customList = computed(() => {
		const isAdmin = isSuperAdmin.value
		return [
			{
				label: '营业数据',
				type: 0,
				show: isAdmin || checkEnv('sys:store:storeStats,sys:managerStats:overview,sys:store:list')
			},
			{
				label: '私教预约',
				type: 1,
				show: isAdmin || checkEnv('sys:privateAppointment:list,sys:privateAppointment:coachBook,sys:store:storeStats,sys:store:list')
			},
			{
				label: '门店会员',
				type: 2,
				show: isAdmin || checkEnv('sys:store:storemember,sys:incomepaydetail:list,sys:store:list,sys:studentCertification:list,sys:vipTransfer:list,sys:coachComment:list')
			}
		]
	})

	const storeList = ref([])
	const canSwitchStore = ref(false)
	const storeSearch = { page: 1, limit: 200, storeName: '', storePhone: '', status: 1 }
	const store = ref({
		storeId: '',
		storeAddrId: '',
		storeName: '全部门店'
	})

	const searchData = ref({
		storeAddrId: '',
		sdate: dayjs().format('YYYY-MM-DD 00:00:00'),
		edate: dayjs().format('YYYY-MM-DD 23:59:59'),
		cardName: 0
	})

	// Tab 0 营业数据
	const overview = ref({
		totalAmount: '0.00',
		grossAmount: '0.00',
		refundAmount: '0.00',
		totalCount: 0,
		categories: []
	})

	const displayCategories = computed(() => {
		const list = overview.value && Array.isArray(overview.value.categories) ? overview.value.categories : []
		const base = list.length > 0 ? list : DEFAULT_CATEGORIES
		return base.map((item) => ({
			...item,
			isNegative: Number(item.amount) < 0
		}))
	})

	// Tab 1 私教预约
	const ptStat = ref({
		bookedCount: 0,
		finishedCount: 0,
		cancelledCount: 0,
		noShowCount: 0
	})
	const ptList = ref([])
	const ptPage = ref(1)
	const ptLimit = 20
	const ptPageTotal = ref(0)
	const ptLoading = ref(false)
	const ptNoPerm = ref(false)

	const coachOptions = ref([{ id: '', coachName: '全部教练' }])
	const coachPickerIndex = ref(0)
	const selectedCoachId = ref('')
	let coachesLoadedStoreKey = null

	const selectedCoachName = computed(() => {
		const item = coachOptions.value[coachPickerIndex.value]
		return (item && item.coachName) || '全部教练'
	})

	const ptTotalCount = computed(() => {
		const s = ptStat.value || {}
		if (s.totalCount !== undefined && s.totalCount !== null) {
			return Number(s.totalCount) || 0
		}
		return (
			(Number(s.bookedCount) || 0) +
			(Number(s.finishedCount) || 0) +
			(Number(s.cancelledCount) || 0) +
			(Number(s.noShowCount) || 0)
		)
	})

	const ptHasMore = computed(() => ptList.value.length < ptPageTotal.value)

	// Tab 2 门店会员
	const userStatus = ref({})
	const memberSummary = ref({
		todayScanCount: 0,
		pendingStudentCertCount: 0,
		pendingVipTransferCount: 0,
		unrepliedCoachCommentCount: 0,
		perms: {
			studentCertList: false,
			studentCertInfo: false,
			studentCertReview: false,
			studentCertManage: false,
			vipTransferList: false,
			vipTransferAudit: false,
			coachCommentList: false,
			coachCommentReply: false,
			coachCommentDelete: false
		}
	})
	const memberSummaryLoaded = ref(false)
	const needRefreshMemberSummaryOnShow = ref(false)

	const visibleMemberEntries = computed(() => {
		const isAdmin = isSuperAdmin.value
		const s = memberSummary.value || {}
		const p = s.perms || {}
		const loaded = memberSummaryLoaded.value

		const canStudentCert = loaded
			? Boolean(p.studentCertList)
			: (isAdmin || checkEnv('sys:studentCertification:list'))
		const canVipTransfer = loaded
			? Boolean(p.vipTransferList)
			: (isAdmin || checkEnv('sys:vipTransfer:list'))
		const canCoachComment = loaded
			? Boolean(p.coachCommentList)
			: (isAdmin || checkEnv('sys:coachComment:list'))

		const todayScan = Number(s.todayScanCount) || 0
		const pendingStu = Number(s.pendingStudentCertCount) || 0
		const pendingTr = Number(s.pendingVipTransferCount) || 0
		const unreplied = Number(s.unrepliedCoachCommentCount) || 0

		const allEntries = [
			{
				key: 'scanRecord',
				icon: 'scan',
				title: '会员扫码记录',
				desc: `今日 ${todayScan} 条 · 查看会员进店扫码记录`,
				badgeText: '',
				badgeUrgent: false,
				show: true
			},
			{
				key: 'studentCert',
				icon: 'file-text',
				title: '学生认证审核',
				desc: '查看学生证资料，审核通过或驳回',
				badgeText: pendingStu > 0 ? `${pendingStu} 待审` : '',
				badgeUrgent: true,
				show: canStudentCert
			},
			{
				key: 'vipTransfer',
				icon: 'reload',
				title: '权益转让审核',
				desc: '核验转让人与受让人，通过或驳回退费',
				badgeText: pendingTr > 0 ? `${pendingTr} 待审` : '',
				badgeUrgent: true,
				show: canVipTransfer
			},
			{
				key: 'storeMember',
				icon: 'search',
				title: '门店会员',
				desc: '直接按姓名或手机号搜索会员、查有效期',
				badgeText: '',
				badgeUrgent: false,
				show: true
			},
			{
				key: 'coachComment',
				icon: 'chat',
				title: '教练评价管理',
				desc: '查看会员评分评价，支持回复与删除',
				badgeText: unreplied > 0 ? `${unreplied} 未回复` : '',
				badgeUrgent: false,
				show: canCoachComment
			}
		]
		return allEntries.filter((item) => item.show)
	})

	let overviewReqSeq = 0
	let ptReqSeq = 0
	let memberSummaryReqSeq = 0
	const needRefreshOverviewOnShow = ref(false)

	function handlePtBookedEvent() {
		needRefreshPtOnShow.value = true
		if (storeReady.value && searchData.value.cardName == 1) {
			loadPrivateAppointments(true)
			needRefreshPtOnShow.value = false
		}
	}

	function handleMemberBadgeDirty() {
		needRefreshMemberSummaryOnShow.value = true
	}

	function handleOtherIncomeDirty() {
		needRefreshOverviewOnShow.value = true
	}

	onLoad(() => {
		user.value = uni.getStorageSync('user') || {}
		if (!uni.getStorageSync('token')) {
			uni.reLaunch({ url: '/pages/login/login' })
			return
		}

		uni.$on('ptBooked', handlePtBookedEvent)
		uni.$on('memberBadgeDirty', handleMemberBadgeDirty)
		uni.$on('otherIncomeDirty', handleOtherIncomeDirty)

		initStores()
	})

	onShow(() => {
		if (needRefreshOverviewOnShow.value && storeReady.value && searchData.value.cardName == 0) {
			needRefreshOverviewOnShow.value = false
			loadOverview()
		}
		if (needRefreshPtOnShow.value && storeReady.value && searchData.value.cardName == 1) {
			needRefreshPtOnShow.value = false
			loadPrivateAppointments(true)
		}
		if (needRefreshMemberSummaryOnShow.value && storeReady.value && searchData.value.cardName == 2) {
			needRefreshMemberSummaryOnShow.value = false
			loadMemberSummary()
		}
	})

	onUnload(() => {
		uni.$off('ptBooked', handlePtBookedEvent)
		uni.$off('memberBadgeDirty', handleMemberBadgeDirty)
		uni.$off('otherIncomeDirty', handleOtherIncomeDirty)
	})

	function initStores() {
		getStoreList(storeSearch)
			.then((res) => {
				const list = Array.isArray(res && res.list) ? res.list : []
				const allowAll = list.length > 1 || isSuperAdmin.value

				if (allowAll) {
					const allItem = { storeId: '', storeAddrId: '', storeName: '全部门店' }
					storeList.value = [allItem, ...list]
					store.value = allItem
					searchData.value.storeAddrId = ''
					canSwitchStore.value = true
				} else if (list.length === 1) {
					storeList.value = list
					store.value = list[0]
					searchData.value.storeAddrId = list[0].storeAddrId != null ? list[0].storeAddrId : ''
					canSwitchStore.value = false
				} else {
					const fallbackName = (user.value && user.value.storeName) || '未配置门店'
					storeList.value = []
					store.value = { storeId: '', storeAddrId: '', storeName: fallbackName }
					searchData.value.storeAddrId = ''
					canSwitchStore.value = false
				}

				storeReady.value = true
				statisticChange(searchData.value['cardName'])
			})
			.catch(() => {
				const fallbackName = isSuperAdmin.value ? '全部门店' : ((user.value && user.value.storeName) || '未配置门店')
				store.value = { storeId: '', storeAddrId: '', storeName: fallbackName }
				searchData.value.storeAddrId = ''
				canSwitchStore.value = false
				storeReady.value = true
				statisticChange(searchData.value['cardName'])
			})
	}

	function openStorePopup() {
		if (!canSwitchStore.value) return
		if (popup.value) {
			popup.value.open()
		}
	}

	function isStoreSelected(item) {
		return String(store.value.storeAddrId ?? '') === String(item.storeAddrId ?? '') &&
			String(store.value.storeId ?? '') === String(item.storeId ?? '')
	}

	function selectStore(item) {
		store.value = item
		searchData.value.storeAddrId = item.storeAddrId !== undefined && item.storeAddrId !== null ? item.storeAddrId : ''
		// 切换门店时重置教练筛选
		selectedCoachId.value = ''
		coachPickerIndex.value = 0
		coachesLoadedStoreKey = null
		if (popup.value) {
			popup.value.close()
		}
		statisticChange(searchData.value['cardName'])
	}

	function statisticChange(type) {
		if (!storeReady.value) return
		switch (Number(type)) {
			case 0:
				loadOverview()
				break
			case 1:
				loadCoachesIfNeeded()
				loadPrivateAppointments(true)
				break
			case 2:
				loadUserStats()
				break
			default:
				break
		}
	}

	function loadOverview() {
		const seq = ++overviewReqSeq
		const params = {
			storeAddrId: searchData.value.storeAddrId,
			sdate: searchData.value.sdate,
			edate: searchData.value.edate
		}
		getManagerOverview(params)
			.then((res) => {
				if (seq !== overviewReqSeq) return
				if (res && typeof res === 'object') {
					overview.value = {
						totalAmount: res.totalAmount != null ? res.totalAmount : '0.00',
						grossAmount: res.grossAmount != null ? res.grossAmount : '0.00',
						refundAmount: res.refundAmount != null ? res.refundAmount : '0.00',
						totalCount: res.totalCount || 0,
						categories: Array.isArray(res.categories) ? res.categories : []
					}
				}
			})
			.catch(() => {
				if (seq !== overviewReqSeq) return
				overview.value = {
					totalAmount: '0.00',
					grossAmount: '0.00',
					refundAmount: '0.00',
					totalCount: 0,
					categories: []
				}
			})
	}

	function loadCoachesIfNeeded() {
		const storeKey = String(searchData.value.storeAddrId ?? '')
		if (coachesLoadedStoreKey === storeKey) return
		coachesLoadedStoreKey = storeKey
		const params = {}
		if (storeKey !== '') {
			params.storeId = storeKey
		}
		getPrivateCoaches(params, false)
			.then((res) => {
				const list = Array.isArray(res) ? res : (res && Array.isArray(res.list) ? res.list : [])
				coachOptions.value = [{ id: '', coachName: '全部教练' }, ...list]
				coachPickerIndex.value = 0
				selectedCoachId.value = ''
			})
			.catch(() => {
				coachOptions.value = [{ id: '', coachName: '全部教练' }]
				coachPickerIndex.value = 0
				selectedCoachId.value = ''
			})
	}

	function onCoachPickerChange(e) {
		const idx = Number(e && e.detail ? e.detail.value : 0)
		coachPickerIndex.value = idx
		const target = coachOptions.value[idx]
		selectedCoachId.value = target && target.id !== '' && target.id != null ? target.id : ''
		loadPrivateAppointments(true)
	}

	function loadPrivateAppointments(reset = true) {
		const seq = ++ptReqSeq
		if (reset) {
			ptPage.value = 1
			ptList.value = []
			ptNoPerm.value = false
		}
		ptLoading.value = true

		const startDate = extractDatePart(searchData.value.sdate)
		const endDate = extractDatePart(searchData.value.edate)
		const params = {
			startDate,
			endDate,
			page: ptPage.value,
			limit: ptLimit
		}
		if (searchData.value.storeAddrId !== '' && searchData.value.storeAddrId != null) {
			params.storeId = searchData.value.storeAddrId
		}
		if (selectedCoachId.value !== '' && selectedCoachId.value != null) {
			params.coachId = selectedCoachId.value
		}

		getPrivateAppointmentList(params, reset)
			.then((res) => {
				if (seq !== ptReqSeq) return
				ptLoading.value = false
				ptNoPerm.value = false

				const stat = (res && res.stat) || {}
				ptStat.value = {
					bookedCount: Number(stat.bookedCount) || 0,
					finishedCount: Number(stat.finishedCount) || 0,
					cancelledCount: Number(stat.cancelledCount) || 0,
					noShowCount: Number(stat.noShowCount) || 0,
					totalCount: stat.totalCount
				}

				const pageData = (res && res.page) || {}
				const rows = Array.isArray(pageData.list) ? pageData.list : []
				ptPageTotal.value = Number(pageData.totalCount) || 0

				if (reset) {
					ptList.value = rows
				} else {
					ptList.value = ptList.value.concat(rows)
				}
			})
			.catch((err) => {
				if (seq !== ptReqSeq) return
				ptLoading.value = false
				if (reset) {
					ptList.value = []
					ptPageTotal.value = 0
					ptStat.value = { bookedCount: 0, finishedCount: 0, cancelledCount: 0, noShowCount: 0 }
				}
				const msg = (err && (err.msg || err.message)) || ''
				if (msg.indexOf('权限') > -1) {
					ptNoPerm.value = true
				}
			})
	}

	function loadMorePt() {
		if (ptLoading.value || !ptHasMore.value) return
		ptPage.value += 1
		loadPrivateAppointments(false)
	}

	function loadUserStats() {
		getUserStatistic({ storeAddressId: searchData.value.storeAddrId })
			.then((res) => {
				const data = res || {}
				userStatus.value = {
					...data,
					all: data['userCount'] > 0 ? ((data['cardCount'] / data['userCount']) * 100).toFixed(2) : 0
				}
			})
			.catch(() => {
				userStatus.value = { userCount: 0, cardCount: 0, cardReNewCount: 0, all: 0 }
			})
		loadMemberSummary()
	}

	function loadMemberSummary() {
		const seq = ++memberSummaryReqSeq
		const params = {}
		if (searchData.value.storeAddrId !== '' && searchData.value.storeAddrId != null) {
			params.storeAddrId = searchData.value.storeAddrId
		}
		getManagerMemberSummary(params, false)
			.then((res) => {
				if (seq !== memberSummaryReqSeq) return
				if (res && typeof res === 'object') {
					memberSummary.value = {
						todayScanCount: Number(res.todayScanCount) || 0,
						pendingStudentCertCount: Number(res.pendingStudentCertCount) || 0,
						pendingVipTransferCount: Number(res.pendingVipTransferCount) || 0,
						unrepliedCoachCommentCount: Number(res.unrepliedCoachCommentCount) || 0,
						perms: res.perms && typeof res.perms === 'object' ? res.perms : memberSummary.value.perms
					}
					memberSummaryLoaded.value = true
				}
			})
			.catch(() => {})
	}

	function extractDatePart(val) {
		if (!val) return dayjs().format('YYYY-MM-DD')
		const str = String(val)
		return str.length >= 10 ? str.slice(0, 10) : str
	}

	function formatMoney(val) {
		if (val === undefined || val === null || val === '') return '0'
		const num = Number(val)
		if (Number.isNaN(num)) return String(val)
		// 去除多余尾随零，保留最多2位小数，如 207.90 -> 207.9、258.00 -> 258，简洁清晰
		return Number.isInteger(num) ? String(num) : String(parseFloat(num.toFixed(2)))
	}

	function formatAppointmentHeader(item) {
		const startDate = extractDatePart(searchData.value.sdate)
		const endDate = extractDatePart(searchData.value.edate)
		const timePart = `${item.startTime || '--'}-${item.endTime || '--'}`
		const coachPart = item.coachName || '未分配教练'
		if (startDate !== endDate && item.appointmentDate) {
			return `${item.appointmentDate} ${timePart} · ${coachPart}`
		}
		return `${timePart} · ${coachPart}`
	}

	function getPtStatusInfo(status) {
		const code = Number(status)
		switch (code) {
			case 1:
				return { text: '待上课', color: '#E95624' }
			case 5:
				return { text: '待确认', color: '#E95624' }
			case 3:
				return { text: '已签课', color: '#18A058' }
			case 2:
				return { text: '已取消', color: '#999999' }
			case 4:
				return { text: '爽约', color: '#E53935' }
			default:
				return { text: '未知', color: '#999999' }
		}
	}

	function changeFunc(date) {
		if (typeof date === 'string' && date.indexOf('_') > -1) {
			searchData.value.sdate = date.split('_')[0]
			searchData.value.edate = date.split('_')[1]
		} else if (date && typeof date === 'object') {
			searchData.value.sdate = date.s
			searchData.value.edate = date.e
		}

		if (searchData.value['cardName'] == 2) return
		statisticChange(searchData.value['cardName'])
	}

	function customChange(e) {
		if (!e) return
		if (e.type == 2) {
			shouDate.value = false
			showTime.value = false
		} else {
			shouDate.value = true
			showTime.value = true
		}

		// 从私教预约(允许未来日期)切回营业数据(禁止未来日期)时，若当前所选日期晚于今天则回落到今天
		if (e.type == 0 && jueliPicker.value && typeof jueliPicker.value.clampToTodayIfFuture === 'function') {
			const clamped = jueliPicker.value.clampToTodayIfFuture()
			if (clamped) {
				searchData.value.sdate = clamped.s
				searchData.value.edate = clamped.e
			}
		}

		searchData.value['cardName'] = e.type
		statisticChange(searchData.value['cardName'])
	}

	function goOrderDetail(bizType, title) {
		const dateText =
			(jueliPicker.value && typeof jueliPicker.value.getDateText === 'function' && jueliPicker.value.getDateText()) ||
			extractDatePart(searchData.value.sdate)
		const storeAddrVal = searchData.value.storeAddrId !== '' && searchData.value.storeAddrId != null ? searchData.value.storeAddrId : ''
		if (bizType === 'other_income' || bizType === 'other_refund') {
			const recordType = bizType === 'other_refund' ? 2 : 1
			const otherQuery = [
				`recordType=${recordType}`,
				`storeAddrId=${encodeURIComponent(storeAddrVal)}`,
				`storeName=${encodeURIComponent(store.value.storeName || '全部门店')}`,
				`sdate=${encodeURIComponent(searchData.value.sdate)}`,
				`edate=${encodeURIComponent(searchData.value.edate)}`,
				`dateText=${encodeURIComponent(dateText)}`
			].join('&')
			uni.navigateTo({
				url: `/pagesA/otherIncome/otherIncome?${otherQuery}`
			})
			return
		}
		const query = [
			`bizType=${encodeURIComponent(bizType)}`,
			`title=${encodeURIComponent(title)}`,
			`storeAddrId=${encodeURIComponent(storeAddrVal)}`,
			`storeName=${encodeURIComponent(store.value.storeName || '全部门店')}`,
			`sdate=${encodeURIComponent(searchData.value.sdate)}`,
			`edate=${encodeURIComponent(searchData.value.edate)}`,
			`dateText=${encodeURIComponent(dateText)}`
		].join('&')
		uni.navigateTo({
			url: `/pagesA/orderDetail/orderDetail?${query}`
		})
	}

	function goCoachBook() {
		const storeAddrId = searchData.value.storeAddrId !== '' && searchData.value.storeAddrId != null ? searchData.value.storeAddrId : ''
		const storeName = store.value.storeName || ''
		uni.navigateTo({
			url: `/pagesA/pt/coachBook?storeAddrId=${encodeURIComponent(storeAddrId)}&storeName=${encodeURIComponent(storeName)}`
		})
	}

	function goMemberSubPage(key) {
		const storeAddrId = searchData.value.storeAddrId !== '' && searchData.value.storeAddrId != null ? searchData.value.storeAddrId : ''
		const storeName = store.value.storeName || '全部门店'
		const p = (memberSummary.value && memberSummary.value.perms) || {}
		const baseQuery = `storeAddrId=${encodeURIComponent(storeAddrId)}&storeName=${encodeURIComponent(storeName)}`
		const routeMap = {
			scanRecord: `/pagesA/member/scanRecord?${baseQuery}`,
			studentCert: `/pagesA/member/studentCert?canReview=${p.studentCertReview ? 1 : 0}&canManage=${p.studentCertManage ? 1 : 0}`,
			vipTransfer: `/pagesA/member/vipTransfer?${baseQuery}&canAudit=${p.vipTransferAudit ? 1 : 0}`,
			storeMember: `/pagesA/member/storeMember?${baseQuery}`,
			coachComment: `/pagesA/member/coachComment?${baseQuery}&canReply=${p.coachCommentReply ? 1 : 0}&canDelete=${p.coachCommentDelete ? 1 : 0}`
		}
		const url = routeMap[key]
		if (url) {
			uni.navigateTo({ url })
		}
	}

	function goCoupon() {
		uni.navigateTo({
			url: '/pagesA/coupon/coupon'
		})
	}

	function logout() {
		uni.showModal({
			title: '确定',
			content: '确定退出当前账号吗？',
			confirmColor: '#E95624',
			complete: (e) => {
				if (e.confirm) {
					uni.removeStorageSync('token')
					uni.removeStorageSync('user')
					uni.removeStorageSync('envList')
					uni.reLaunch({
						url: '/pages/login/login'
					})
				}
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
	:deep(.uv-drop-down) {
		border-bottom: none !important;
	}

	.store-trigger {
		max-width: 440rpx;
	}

	.store-title {
		margin-right: 12rpx;
		font-size: 30rpx;
		font-weight: bold;
		color: #333;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}

	.store-scroll {
		max-height: 65vh;
	}

	.store-item {
		margin: 0 30rpx;
		padding: 30rpx 0;
		border-bottom: 1rpx solid #eee;
		font-size: 28rpx;
		color: #333;
	}

	.active-store-text {
		color: #E95624;
		font-weight: bold;
	}

	.store-empty {
		text-align: center;
		color: #999;
		padding: 40rpx 0;
		font-size: 26rpx;
	}

	.content {
		margin: 30rpx;
		background: #fff;
		border-radius: 20rpx;
		padding: 32rpx 26rpx;
	}

	.top-count {
		margin-top: 64rpx;
		margin-bottom: 48rpx;
	}

	.count-item {
		text-align: center;
	}

	.total-click {
		padding: 10rpx 24rpx;
	}

	.big-number {
		font-size: 60rpx;
		font-weight: bold;
		color: #222;
		line-height: 1.2;
	}

	.big-unit {
		font-size: 26rpx;
		font-weight: normal;
		color: #666;
		margin-left: 6rpx;
	}

	.string {
		font-size: 24rpx;
		color: #666;
		margin-top: 18rpx;
	}

	.total-sub {
		font-size: 24rpx;
		color: #E95624;
		margin-top: 16rpx;
	}

	.category-grid {
		display: grid;
		grid-template-columns: repeat(3, 1fr);
		row-gap: 44rpx;
		column-gap: 12rpx;
		padding: 12rpx 0 16rpx;
	}

	.category-cell {
		text-align: center;
		padding: 8rpx 4rpx;
	}

	.cat-amount {
		font-size: 30rpx;
		font-weight: bold;
		color: #222;
		line-height: 1.3;
		word-break: break-all;
	}

	.cat-amount-refund {
		color: #E53935;
	}

	.cat-label {
		font-size: 24rpx;
		color: #666;
		margin-top: 10rpx;
	}

	.cat-count {
		font-size: 22rpx;
		color: #999;
		margin-top: 6rpx;
	}

	.member-top-count {
		margin-top: 44rpx;
		margin-bottom: 36rpx;
	}

	.member-grid {
		display: grid;
		grid-template-columns: repeat(3, 1fr);
		column-gap: 12rpx;
		padding: 8rpx 0 32rpx;
	}

	.member-cell {
		text-align: center;
	}

	.member-menu-list {
		border-top: 1rpx solid #F2F2F2;
		margin-top: 8rpx;
	}

	.member-menu-item {
		display: flex;
		align-items: center;
		padding: 26rpx 4rpx;
		border-bottom: 1rpx solid #F5F5F5;
	}

	.member-menu-item:last-child {
		border-bottom: none;
		padding-bottom: 10rpx;
	}

	.member-menu-icon {
		width: 68rpx;
		height: 68rpx;
		border-radius: 16rpx;
		background: #FFF3EE;
		display: flex;
		align-items: center;
		justify-content: center;
		flex-shrink: 0;
		margin-right: 24rpx;
	}

	.member-menu-info {
		flex: 1;
		min-width: 0;
		margin-right: 16rpx;
	}

	.member-menu-title {
		font-size: 28rpx;
		font-weight: bold;
		color: #222;
		line-height: 1.3;
	}

	.member-menu-desc {
		font-size: 23rpx;
		color: #999;
		margin-top: 8rpx;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}

	.member-menu-badge {
		flex-shrink: 0;
		font-size: 22rpx;
		padding: 6rpx 18rpx;
		border-radius: 999rpx;
		font-weight: 500;
		margin-right: 12rpx;
		line-height: 1.2;
	}

	.member-menu-badge-urgent {
		background: #E95624;
		color: #FFFFFF;
	}

	.member-menu-badge-soft {
		background: #FFF1EB;
		color: #E95624;
	}

	/* 私教预约 Tab */
	.pt-box {
		padding-top: 32rpx;
	}

	.pt-top-bar {
		display: flex;
		align-items: center;
		justify-content: space-between;
		padding: 12rpx 0 32rpx;
		border-bottom: 1rpx solid #EEEEEE;
	}

	.pt-stats {
		display: flex;
		align-items: center;
		flex: 1;
	}

	.pt-stat-item {
		flex: 1;
		text-align: center;
	}

	.pt-stat-num {
		font-size: 38rpx;
		font-weight: bold;
		color: #222;
		line-height: 1.2;
	}

	.pt-stat-orange {
		color: #E95624;
	}

	.pt-stat-label {
		font-size: 22rpx;
		color: #666;
		margin-top: 8rpx;
	}

	.pt-book-btn {
		flex-shrink: 0;
		margin-left: 16rpx;
		padding: 16rpx 24rpx;
		background: #E95624;
		color: #fff;
		font-size: 24rpx;
		font-weight: 500;
		border-radius: 36rpx;
		white-space: nowrap;
	}

	.pt-list-section {
		padding-top: 28rpx;
	}

	.pt-list-header {
		margin-bottom: 20rpx;
	}

	.pt-list-title {
		font-size: 28rpx;
		font-weight: bold;
		color: #333;
	}

	.coach-filter {
		padding: 10rpx 20rpx;
		background: #F5F5F5;
		border-radius: 28rpx;
		font-size: 24rpx;
		color: #333;
	}

	.coach-filter-text {
		max-width: 180rpx;
		overflow: hidden;
		text-overflow: ellipsis;
		white-space: nowrap;
	}

	.coach-filter-arrow {
		font-size: 18rpx;
		color: #666;
		margin-left: 8rpx;
	}

	.pt-empty {
		text-align: center;
		color: #999;
		font-size: 26rpx;
		padding: 56rpx 0 32rpx;
	}

	.pt-record-item {
		padding: 24rpx 0;
		border-bottom: 1rpx solid #F0F0F0;
	}

	.pt-record-item:last-child {
		border-bottom: none;
	}

	.pt-row-1 {
		margin-bottom: 12rpx;
	}

	.pt-time-coach {
		font-size: 28rpx;
		font-weight: bold;
		color: #222;
	}

	.pt-status {
		font-size: 24rpx;
		font-weight: 500;
		flex-shrink: 0;
		margin-left: 16rpx;
	}

	.pt-row-2 {
		font-size: 26rpx;
		color: #444;
		line-height: 1.4;
	}

	.pt-row-3 {
		font-size: 22rpx;
		color: #999;
		margin-top: 8rpx;
	}

	.pt-load-more {
		text-align: center;
		padding: 24rpx 0 8rpx;
		font-size: 26rpx;
		color: #E95624;
	}

	.pt-no-more {
		text-align: center;
		padding: 24rpx 0 8rpx;
		font-size: 22rpx;
		color: #999;
	}

	.coupon {
		margin: 0 30rpx;
		padding: 32rpx 26rpx;
		background-color: #fff;
		border-radius: 20rpx;
		font-size: 28rpx;
		color: #333;
	}

	.logout {
		margin: 30rpx;
		padding: 32rpx 0;
		font-size: 30rpx;
		background: #fff;
		text-align: center;
		border-radius: 20rpx;
		color: #333;
	}
</style>
