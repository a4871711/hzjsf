<template>
	<view class="benefit-page">
		<view class="tabs">
			<view class="tab" :class="{ active: activeStatus === item.value }" v-for="item in tabs" :key="item.label"
				:data-status="item.value" @click="changeStatus">{{ item.label }}</view>
		</view>

		<view class="list" v-if="list.length">
			<view class="card" v-for="item in list" :key="item.benefitId">
				<view class="head">
					<view class="name">{{ item.productName || '私教课程' }}</view>
					<text class="source" v-if="Number(item.orderSource) === 1">赠送</text>
					<text class="status" :class="item.statusClassName">{{ item.statusLabel }}</text>
				</view>
				<view class="store" v-if="item.sharedAccount">共享课程 · 与购买人共用课时</view>
				<view class="store">{{ item.storeName || '适用门店' }} · {{ Number(item.serviceType) === 2 ? '一对多' : '一对一' }}</view>
				<view class="store" v-if="Number(item.lessonLimitType) === 2">有效期内不限总课次</view>
				<view class="gift-coach" v-if="Number(item.orderSource) === 1">仅可预约赠送教练：{{ item.coachName || '--' }}</view>
				<view class="lesson-box" v-if="item.isMonthlyFlag">
					<view><text>{{ item.remainingDaysText }}</text><text>剩余天数</text></view>
					<view><text>{{ item.frozenLessons || 0 }}</text><text>已预约</text></view>
					<view><text>{{ item.usedLessons || 0 }}</text><text>已完成</text></view>
					<view><text>{{ item.validityDaysText }}</text><text>总天数</text></view>
				</view>
				<view class="lesson-box" v-else>
					<view><text>{{ item.remainingLessons || 0 }}</text><text>剩余可约</text></view>
					<view><text>{{ item.frozenLessons || 0 }}</text><text>已预约</text></view>
					<view><text>{{ item.usedLessons || 0 }}</text><text>已完成</text></view>
					<view><text>{{ item.totalLessons || 0 }}</text><text>总课时</text></view>
				</view>
				<view class="row"><text>权益编号</text><text>{{ item.benefitNo || '--' }}</text></view>
				<view class="row" v-if="!item.sharedAccount"><text>购买时间</text><text>{{ item.purchasedAtText }}</text></view>
                <view class="row"><text>{{ item.activationPending ? '预计生效' : '生效时间' }}</text><text>{{ item.effectiveAtText }}</text></view>
                <view class="row" v-if="item.activationPending"><text>生效规则</text><text>7天内首次完成上课即提前生效</text></view>
                <view class="row"><text>有效期至</text><text>{{ item.expireAtText }}</text></view>
				<view class="row pause-row" v-if="Number(item.status) === 5"><text>请假状态</text><text>{{ item.pauseStartedAtText }}起 · 结束后自动顺延</text></view>
				<view class="row"><text>上课规则</text><text>每 {{ item.lessonLimitPeriodDays || 1 }} 天最多 {{ item.dailyLessonLimit || 1 }} 节，每天最多 {{ item.maxLessonsPerDay || 1 }} 节</text></view>
				<view class="installment-box" v-if="item.installmentPlanId">
					<view class="installment-head" @click="toggleInstallment(item)">
						<view>
							<text>课程分期记录</text>
							<text class="installment-summary">已付 {{ paidPeriodCount(item) }}/{{ item.installmentCount || 0 }} 期</text>
						</view>
						<text>{{ item.installmentExpanded ? '收起' : '查看详情' }} ›</text>
					</view>
					<view v-if="item.installmentExpanded" class="installment-content">
						<view v-if="item.installmentLoading" class="installment-loading">分期记录加载中...</view>
						<view v-for="bill in item.installmentBills" :key="bill.id" class="installment-row">
							<view class="installment-period">
								<text>第{{ bill.periodNo }}期</text>
								<text>{{ bill.durationDays || '--' }}天 · ¥{{ priceText(bill.dueAmount) }}</text>
							</view>
							<view class="installment-state" :class="bill.statusClassName">{{ bill.statusLabel }}</view>
							<view v-if="bill.canPayFlag" class="installment-pay"
								:class="{ disabled: item.installmentPaying }" @click.stop="payInstallment(item, bill)">
								{{ item.installmentPaying ? '支付中' : '立即支付' }}
							</view>
						</view>
					</view>
				</view>
				<view class="foot" v-if="item.canBookFlag">
					<view class="book-btn" @click="goBook(item)">立即预约</view>
				</view>
			</view>
		</view>

		<view class="empty" v-else-if="loaded">
			<text>暂无私教课时权益</text>
			<view class="empty-btn" @click="goBuy">去购买课程</view>
		</view>
		<view class="more" v-if="list.length">{{ noMore ? '已经到底了' : '上拉加载更多' }}</view>
	</view>
</template>

<script>
	import { requestWechatPay } from "@/common/utils/private-payment.js"
	import {
		getPrivateBenefits,
		getPrivateInstallmentDetail,
		payPrivateInstallmentBill
	} from '@/api/private-training.js'

	export default {
		data() {
			return {
				tabs: [
					{ label: '全部', value: '' },
					{ label: '待生效', value: 6 },
					{ label: '生效中', value: 1 },
					{ label: '已用完', value: 2 },
					{ label: '已过期', value: 3 },
					{ label: '已退款', value: 4 },
					{ label: '请假中', value: 5 }
				],
				activeStatus: '',
				list: [],
				page: 1,
				limit: 10,
				total: 0,
				loaded: false,
				loading: false,
				noMore: false,
				listRequestSeq: 0
			}
		},
		onShow() {
			this.loadList(true);
		},
		onPullDownRefresh() {
			this.loadList(true, () => uni.stopPullDownRefresh());
		},
		onReachBottom() {
			if (!this.noMore) this.loadList(false);
		},
		methods: {
			changeStatus(event) {
				const dataset = event && event.currentTarget ? event.currentTarget.dataset : null;
				const rawStatus = dataset && dataset.status !== undefined ? dataset.status : '';
				const status = rawStatus === '' ? '' : Number(rawStatus);
				// 请求未结束时仍允许切换标签，避免页面停留在旧的空列表。
				if (this.activeStatus === status && !this.loading) return;
				this.activeStatus = status;
				this.loadList(true);
			},
			loadList(reset, done) {
				// 仅拦截重复上拉翻页；返回页面和切换标签的刷新请求必须执行。
				if (this.loading && !reset) {
					done && done();
					return;
				}
				if (reset) {
					this.page = 1;
					this.noMore = false;
				}
				const requestSeq = ++this.listRequestSeq;
				this.loading = true;
				const params = { page: this.page, limit: this.limit };
				if (this.activeStatus !== '') params.status = this.activeStatus;
				getPrivateBenefits(params).then((res) => {
					// 只接受最后一次刷新的结果，防止旧请求把新课程列表覆盖掉。
					if (requestSeq !== this.listRequestSeq) {
						done && done();
						return;
					}
					const data = res.data || {};
					const rawList = Array.isArray(data.list) ? data.list : [];
					const rows = rawList.map((item) => Object.assign({}, item, {
						isMonthlyFlag: Number(item.settlementMode) === 2 || Number(item.lessonLimitType) === 2 || Number(item.productTypeId) === 3,
						validityDaysText: this.dayText(item.validityDays),
						remainingDaysText: this.dayText(item.remainingDays == null && Number(item.settlementMode) === 2 ? item.validityDays : item.remainingDays),
						statusLabel: this.statusText(item),
						statusClassName: this.statusClass(item),
						canBookFlag: this.canBook(item),
						expireAtText: Number(item.settlementMode) === 2 && !item.expireAt ? '首次上课后起算' : this.expireText(item.expireAt),
                        activationPending: Number(item.activationPending) === 1,
                        purchasedAtText: this.dateTimeText(item.purchasedAt),
                        effectiveAtText: Number(item.settlementMode) === 2 && !item.effectiveAt ? '首次上课生效' : this.dateTimeText(item.effectiveAt),
						pauseStartedAtText: this.dateTimeText(item.pauseStartedAt),
						installmentExpanded: false,
						installmentLoading: false,
						installmentPaying: false,
						installmentPlan: null,
						installmentBills: []
					}));
					this.total = Number(data.totalCount || 0);
					this.list = reset ? rows : this.list.concat(rows);
					this.noMore = this.list.length >= this.total;
					if (!this.noMore) this.page += 1;
					this.loaded = true;
					this.loading = false;
					done && done();
				}).catch((e) => {
					if (requestSeq !== this.listRequestSeq) {
						done && done();
						return;
					}
					this.loaded = true;
					this.loading = false;
					this.config.Toast((e && e.message) || '权益加载失败');
					done && done();
				});
			},
			toggleInstallment(item) {
				item.installmentExpanded = !item.installmentExpanded;
				if (item.installmentExpanded && !item.installmentBills.length) this.loadInstallment(item);
			},
			loadInstallment(item) {
				item.installmentLoading = true;
				return getPrivateInstallmentDetail({ planId: item.installmentPlanId }).then((res) => {
					const data = res.data || {};
					item.installmentPlan = data.plan || {};
					item.installmentCount = item.installmentPlan.installmentCount || item.installmentCount;
					item.installmentCurrentPeriod = item.installmentPlan.currentPeriod || item.installmentCurrentPeriod;
					item.installmentStatus = item.installmentPlan.status || item.installmentStatus;
					// 旧版 uni-app 编译器不支持在嵌套 v-for 的 class 表达式中同时传入 item 和 bill。
					// 因此在数据加载时提前计算展示字段，模板只读取 bill 自身属性，避免 render 函数编译为空。
					const rawBills = Array.isArray(data.bills) ? data.bills : [];
					item.installmentBills = rawBills.map((bill) => Object.assign({}, bill, {
						statusLabel: this.installmentStatusText(item, bill),
						statusClassName: this.installmentStatusClass(item, bill),
						canPayFlag: this.canPayInstallment(item, bill)
					}));
					item.installmentLoading = false;
				}).catch((e) => {
					item.installmentLoading = false;
					this.config.Toast((e && e.message) || '分期记录加载失败');
				});
			},
			paidPeriodCount(item) {
				if (item.installmentBills && item.installmentBills.length) {
					return item.installmentBills.filter((bill) => Number(bill.status) === 1).length;
				}
				if (Number(item.installmentStatus) === 2) return Number(item.installmentCount || 0);
				return Math.max(1, Number(item.installmentCurrentPeriod || 1) - 1);
			},
			installmentStatusText(item, bill) {
				if (Number(bill.status) === 1) return '已支付';
				if (Number(bill.status) === 3) return '已关闭';
				if (Number(bill.periodNo) === Number(item.installmentCurrentPeriod)) {
					return Number(bill.status) === 2 ? '已逾期，待支付' : '待支付';
				}
				return '未开始';
			},
			installmentStatusClass(item, bill) {
				if (Number(bill.status) === 1) return 'is-paid';
				if (Number(bill.periodNo) === Number(item.installmentCurrentPeriod)) return 'is-current';
				return 'is-waiting';
			},
			canPayInstallment(item, bill) {
				return Number(item.status) !== 2 && Number(item.status) !== 4 &&
					(Number(bill.status) === 0 || Number(bill.status) === 2) &&
					Number(bill.periodNo) === Number(item.installmentCurrentPeriod);
			},
			payInstallment(item, bill) {
				if (item.installmentPaying) return;
				item.installmentPaying = true;
				payPrivateInstallmentBill({ billId: bill.id }).then((res) => {
					const data = res.data || {};
					return this.requestWechatPay(data.payParams || {});
				}).then(() => {
					this.config.Toast('支付已提交，到账后自动延长有效期');
					return this.delay(1200).then(() => this.loadInstallment(item));
				}).catch((e) => {
					const canceled = e && e.errMsg && e.errMsg.indexOf('cancel') !== -1;
					this.config.Toast(canceled ? '支付已取消' : ((e && e.message) || '本期支付失败'));
				}).then(() => {
					item.installmentPaying = false;
				});
			},
			requestWechatPay,
			delay(ms) {
				return new Promise((resolve) => setTimeout(resolve, ms));
			},
			priceText(value) {
				const n = Number(value || 0);
				return isNaN(n) ? '0.00' : n.toFixed(2);
			},
			dayText(value) {
				if (Number(value) === -1) return '长期';
				const days = Number(value || 0);
				return isNaN(days) ? '0' : String(Math.max(0, Math.ceil(days)));
			},
			canBook(item) {
				// 不限总课次的权益不扣剩余数，仍按状态和有效期控制预约。
				return Number(item.status) === 1 && (Number(item.lessonLimitType) === 2 || Number(item.remainingLessons) > 0) && !this.isExpired(item.expireAt);
			},
			goBook(item) {
				let url = '/pagesA/private_booking/private_booking?benefitId=' + item.benefitId +
					'&productId=' + item.productId + '&storeId=' + item.storeId +
					'&productName=' + encodeURIComponent(item.productName || '私教课程') +
					'&lessonLimitPeriodDays=' + (item.lessonLimitPeriodDays || 1) +
					'&dailyLessonLimit=' + (item.dailyLessonLimit || 1) +
					'&maxLessonsPerDay=' + (item.maxLessonsPerDay || 1);
				uni.navigateTo({ url });
			},
			statusText(item) {
				if (Number(item.activationPending) === 1) return '待生效';
				if (Number(item.status) === 1 && this.isExpired(item.expireAt)) return '已过期';
				return ({ 1: '生效中', 2: '已用完', 3: '已过期', 4: '已退款', 5: '请假中' })[Number(item.status)] || '未知';
			},
			statusClass(item) {
				if (Number(item.status) === 5) return 'is-paused';
				return this.canBook(item) ? 'is-active' : 'is-gray';
			},
			isExpired(value) {
				if (!value) return false;
				const m = typeof value === 'string' && /^(\d{4})[-/](\d{1,2})[-/](\d{1,2})/.exec(value.trim());
				if (m) {
					const nextDayStart = new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3]) + 1).getTime();
					return !isNaN(nextDayStart) && nextDayStart <= Date.now();
				}
				const d = new Date(value);
				if (isNaN(d.getTime())) return false;
				return new Date(d.getFullYear(), d.getMonth(), d.getDate() + 1).getTime() <= Date.now();
			},
			expireText(value) {
				if (!value) return '长期有效';
				const d = new Date(typeof value === 'string' ? value.replace(/-/g, '/') : value);
				if (isNaN(d.getTime())) return String(value);
				const p = (n) => n < 10 ? '0' + n : '' + n;
				return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate());
			},
			dateTimeText(value) {
				if (!value) return '--';
				const d = new Date(typeof value === 'string' ? value.replace(/-/g, '/') : value);
				if (isNaN(d.getTime())) return String(value);
				const p = (n) => n < 10 ? '0' + n : '' + n;
				return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate()) + ' ' + p(d.getHours()) + ':' + p(d.getMinutes());
			},
			goBuy() {
				uni.switchTab({ url: '/pages/private_course/private_course' });
			}
		}
	}
</script>

<style lang="scss" scoped>
	page { background: #F4F4F4; }
	.benefit-page { min-height: 100vh; background: #F4F4F4; padding-bottom: 30rpx; }
	.tabs { display: flex; flex-wrap: wrap; gap: 10rpx 0; width: 100%; padding: 20rpx 24rpx; background: #FFF; box-sizing: border-box; }
	.tab { display: flex; flex: 0 0 calc(25% - 14rpx); min-width: 0; height: 60rpx; margin-right: 14rpx; padding: 0; align-items: center; justify-content: center; border-radius: 30rpx; background: #F5F5F5; color: #777; font-size: 24rpx; box-sizing: border-box; }
	.tab:last-child { margin-right: 0; }
	.tab.active { color: #FFF; background: #E15B00; font-weight: 700; }
	.list { padding: 24rpx; }
	.card { margin-bottom: 20rpx; padding: 28rpx; background: #FFF; border-radius: 20rpx; }
	.head { display: flex; align-items: center; }
	.name { flex: 1; color: #222; font-size: 32rpx; font-weight: 900; }
	.status { font-size: 23rpx; font-weight: 700; }
	.source { margin-right: 16rpx; padding: 5rpx 14rpx; color: #E15B00; background: #FFF1E8; border-radius: 20rpx; font-size: 21rpx; font-weight: 700; }
	.status.is-active { color: #2FA65A; }
	.status.is-paused { color: #409EFF; }
	.status.is-gray { color: #999; }
	.store { margin-top: 10rpx; color: #888; font-size: 23rpx; }
	.gift-coach { margin-top: 12rpx; color: #E15B00; font-size: 23rpx; }
	.lesson-box { display: flex; margin: 28rpx 0 18rpx; padding: 24rpx 10rpx; background: #FFF7F1; border-radius: 14rpx; }
	.lesson-box view { width: 25%; display: flex; flex-direction: column; align-items: center; color: #999; font-size: 20rpx; }
	.lesson-box text:first-child { margin-bottom: 8rpx; color: #E15B00; font-size: 34rpx; font-weight: 900; }
	.row { display: flex; min-height: 54rpx; align-items: center; color: #999; font-size: 22rpx; }
	.row text:last-child { flex: 1; margin-left: 20rpx; color: #555; text-align: right; }
	.pause-row text:last-child { color: #409EFF; }
	.installment-box { margin-top: 18rpx; border-top: 1rpx solid #EEE; }
	.installment-head { display: flex; align-items: center; justify-content: space-between; padding: 22rpx 0 8rpx; color: #333; font-size: 24rpx; font-weight: 700; }
	.installment-head > text { color: #E15B00; font-size: 22rpx; font-weight: 500; }
	.installment-summary { margin-left: 14rpx; color: #999; font-size: 21rpx; font-weight: 500; }
	.installment-content { margin-top: 12rpx; padding: 4rpx 20rpx; background: #FAFAFA; border-radius: 14rpx; }
	.installment-loading { padding: 24rpx 0; color: #999; text-align: center; font-size: 22rpx; }
	.installment-row { display: flex; min-height: 88rpx; align-items: center; border-bottom: 1rpx solid #EEE; }
	.installment-row:last-child { border-bottom: 0; }
	.installment-period { flex: 1; display: flex; flex-direction: column; color: #333; font-size: 24rpx; font-weight: 700; }
	.installment-period text:last-child { margin-top: 6rpx; color: #999; font-size: 20rpx; font-weight: 400; }
	.installment-state { margin-left: 12rpx; font-size: 21rpx; }
	.installment-state.is-paid { color: #2FA65A; }
	.installment-state.is-current { color: #E15B00; }
	.installment-state.is-waiting { color: #AAA; }
	.installment-pay { margin-left: 14rpx; padding: 10rpx 18rpx; color: #FFF; background: #E15B00; border-radius: 25rpx; font-size: 21rpx; }
	.installment-pay.disabled { opacity: .55; }
	.foot { display: flex; margin-top: 20rpx; padding-top: 20rpx; justify-content: flex-end; border-top: 1rpx solid #EEE; }
	.book-btn { display: flex; height: 64rpx; padding: 0 30rpx; align-items: center; justify-content: center; color: #FFF; background: #E15B00; border-radius: 34rpx; font-size: 25rpx; font-weight: 700; }
	.empty { min-height: 560rpx; display: flex; flex-direction: column; align-items: center; justify-content: center; color: #999; font-size: 26rpx; }
	.empty-btn { margin-top: 25rpx; padding: 15rpx 40rpx; color: #FFF; background: #E15B00; border-radius: 38rpx; }
	.more { padding: 14rpx; color: #AAA; text-align: center; font-size: 22rpx; }
</style>
