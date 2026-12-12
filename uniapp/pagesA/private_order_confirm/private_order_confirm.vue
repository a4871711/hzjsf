<template>
	<view class="confirm-page" v-if="loaded">
		<view class="product-card">
			<image class="product-cover" :src="product.coverUrl || fallbackCover" mode="aspectFill"></image>
			<view class="product-main">
				<view class="product-head">
					<text class="product-name">{{ product.productName || '私教课程' }}</text>
					<text class="product-price">¥{{ priceText(payableAmount) }}</text>
				</view>
				<view class="tag-row">
					<text class="tag primary">私教课程</text>
					<text class="tag">{{ serviceTypeText(product.serviceType, product.bookingCapacity) }}</text>
				</view>
				<view class="product-meta">
					<text v-if="Number(product.lessonLimitType) === 2">不限总课次 · </text><text v-else-if="Number(product.lessonCountVisible) !== 0">{{ product.lessonCount || 0 }} 课时 · </text>单次 {{ product.durationMinutes || 0 }} 分钟 · 有效期 {{ validityText(product.validityDays) }}
				</view>
			</view>
		</view>

		<view class="section-title">选择销售人 <text>（可选）</text></view>
		<view class="coach-panel">
			<picker :range="coachOptions" range-key="coachName" :value="coachIndex" @change="onCoachChange">
				<view class="coach-picker-row clickable">
					<view>
						<view class="coach-picker-label">{{ selectedCoach ? (selectedCoach.coachName || '销售人') : '不指定销售人' }}</view>
						<view class="coach-picker-tip">{{ selectedCoach ? (selectedCoach.mobile || '本次购买对应的销售人') : '请选择本次购买对应的销售人' }}</view>
					</view>
					<text class="coach-picker-arrow">›</text>
				</view>
			</picker>
			<view class="empty-coach" v-if="coachLoadFailed">销售人列表加载失败，可先不指定销售人</view>
			<view class="empty-coach" v-else-if="coachesLoaded && !coaches.length">暂无可选销售人，可先不指定</view>
			<view class="empty-coach" v-else-if="!coachesLoaded">销售人信息加载中...</view>
		</view>

		<view class="info-card">
			<picker :range="stores" range-key="storeName" :value="storeIndex" @change="onStoreChange">
				<view class="info-row clickable">
					<text class="row-label">购买门店</text>
					<text class="row-value strong">{{ selectedStore ? selectedStore.storeName : '请选择' }} ›</text>
				</view>
			</picker>
			<view class="info-row no-border">
				<text class="row-label">适用门店</text>
				<text class="row-value muted">{{ product.storeNames || (selectedStore && selectedStore.storeName) || '--' }}</text>
			</view>
		</view>

		<view class="price-card">
			<view class="price-row"><text>商品原价</text><text class="strong">¥{{ priceText(productOriginalAmount) }}</text></view>
			<view class="price-row" v-if="hasBenefitPrice">
				<text>权益优惠后金额</text>
				<text class="discount">¥{{ priceText(quote.benefitPrice) }}</text>
			</view>
			<picker v-else-if="isNormalPurchase" :range="benefitPurchaseOptions" range-key="label"
				:value="benefitOptionIndex" :disabled="!benefitPurchaseOptions.length" @change="onBenefitChange">
				<view class="price-row clickable">
					<text>权益优惠</text>
					<text class="muted">{{ benefitPurchaseOptions.length ? '选择权益优惠 ›' : '暂无可购权益' }}</text>
				</view>
			</picker>
			<view class="price-row" v-else><text>优惠金额</text><text class="discount">- ¥{{ priceText(displayDiscountAmount) }}</text></view>
            <picker v-if="isNormalPurchase" :range="couponOptions" range-key="label"
                :value="couponIndex" :disabled="pricingBusy || submitting" @change="onCouponChange">
                <view class="price-row clickable"><text>优惠券</text><text class="muted">{{ couponOptions[couponIndex].label }} ›</text></view>
            </picker>
            <view class="price-row" v-if="Number(quote.couponDiscountAmount) > 0"><text>优惠券抵扣</text><text class="discount">- ¥{{ priceText(quote.couponDiscountAmount) }}</text></view>
			<view class="price-row total no-border"><text>应付金额</text><text>¥{{ priceText(payableAmount) }}</text></view>
		</view>

		<view class="section-title payment-title">支付方式</view>
		<view class="payment-card">
			<view class="payment-row" @click="selectPayMethod(1)">
				<view class="pay-icon wechat">微</view>
				<view class="pay-copy"><view>微信支付 <text>推荐使用</text></view></view>
				<view class="radio" :class="{ checked: payMethod === 1 }"><text v-if="payMethod === 1">✓</text></view>
			</view>
			<view class="payment-row no-border" :class="{ disabled: !installmentAvailable }" @click="selectPayMethod(4)">
				<view class="pay-icon installment">期</view>
				<view class="pay-copy">
					<view>分期购买
						<text v-if="installmentAvailable">第1期 ¥{{ priceText(quote.installmentDownPaymentAmount) }} · 共 {{ quote.installmentCount }} 期</text>
						<text v-else>该商品不可分期</text>
					</view>
				</view>
				<view class="radio" :class="{ checked: payMethod === 4 }"><text v-if="payMethod === 4">✓</text></view>
			</view>
			<view class="installment-preview" v-if="installmentAvailable && quote.installmentPeriods && quote.installmentPeriods.length">
				<view v-for="period in quote.installmentPeriods" :key="period.periodNo">
					<text>第{{ period.periodNo }}期</text>
					<text>{{ period.durationDays }}天</text>
					<text>¥{{ priceText(period.amount) }}</text>
				</view>
				<text class="installment-note">后续每期由您主动支付，不会自动扣款</text>
			</view>
		</view>

		<view class="refund-tip">
			<text class="shield">◇</text>
			<text>{{ refundText(product) }}</text>
		</view>

		<view class="contract-consent">
			<view class="contract-check" :class="{ checked: contractAccepted }" @click="toggleContract">
				<text v-if="contractAccepted">✓</text>
			</view>
			<view class="contract-copy" @click="toggleContract">
				我已阅读并同意
				<text class="contract-link" @click.stop="openContract">《私教课程购买合同》</text>
			</view>
		</view>

		<view class="bottom-bar">
			<view class="bottom-amount">
				<text>{{ payMethod === 4 ? '本次第1期' : '应付' }}</text>
				<view>¥{{ priceText(currentPaymentAmount) }}</view>
			</view>
			<view class="submit-btn" :class="{ disabled: submitting || !canSubmit }" @click="submitOrder">
				{{ submitting ? '处理中...' : '确认支付' }}
			</view>
		</view>
	</view>
</template>

<script>
	import {
		getPrivateProductDetail,
        getUsableLegacyPrivateCoupons,
		getUsablePrivateCoupons,
		getPrivateProductStores,
		getProductSalespeople,
		quotePrivateOrder,
		createPrivateOrder,
		cancelPrivateOrder,
		confirmPrivateOrderWechatPay
	} from '@/api/private-training.js'

	export default {
		data() {
			return {
				productId: '',
                legacyCouponId: '',
                memberCouponId: '',
                couponOptions: [{ couponId: '', memberCouponId: '', label: '不使用优惠券' }],
                couponIndex: 0,
                pricingBusy: false,
                pricingFailed: false,
                pricingVersion: 0,
				preferredStoreId: '',
				marketingType: 0,
				marketingActivityId: '',
				product: {},
				stores: [],
				storeIndex: 0,
				coaches: [],
				coachesLoaded: false,
				coachLoadFailed: false,
				coachIndex: 0,
				selectedCoachId: '',
				benefitOptionIndex: 0,
				waitingForBenefitReturn: false,
				quote: {},
				payMethod: 1,
				contractAccepted: false,
				loaded: false,
				submitting: false,
				fallbackCover: '/static/image/card_bg.png'
			}
		},
		computed: {
			selectedStore() {
				return this.stores[this.storeIndex] || null;
			},
			coachOptions() {
				return [{ id: '', coachName: '不指定销售人' }].concat(this.coaches);
			},
			selectedCoach() {
				return this.coaches.find((item) => String(item.id) === String(this.selectedCoachId)) || null;
			},
			isNormalPurchase() {
				return Number(this.marketingType) === 0;
			},
			hasBenefitPrice() {
				if (!this.isNormalPurchase) return false;
				const explicitFlag = this.quote.hasBenefitPrice;
				if (explicitFlag !== undefined && explicitFlag !== null) {
					return explicitFlag === true || Number(explicitFlag) === 1;
				}
				// 兼容尚未返回 hasBenefitPrice 的旧接口；ID=0 表示没有实际命中权益。
				return Number(this.quote.benefitVipCardId) > 0
					&& this.quote.benefitPrice !== undefined && this.quote.benefitPrice !== null;
			},
			benefitPurchaseOptions() {
				const list = Array.isArray(this.quote.benefitPriceOptions) ? this.quote.benefitPriceOptions : [];
				return list.map((item) => Object.assign({}, item, {
					label: (item.cardName || '权益卡') + ' · 优惠后 ¥' + this.priceText(item.benefitPrice)
				}));
			},
			productOriginalAmount() {
				const amount = this.quote.productOriginalAmount;
				return amount !== undefined && amount !== null ? amount : (this.product.salePrice || 0);
			},
			displayDiscountAmount() {
				// 普通购买只展示权益优惠，活动购买继续展示活动价优惠。
				const amount = Number(this.marketingType) === 0
					? this.quote.benefitDiscountAmount
					: this.quote.activityDiscountAmount;
				return amount !== undefined && amount !== null ? amount : 0;
			},
			payableAmount() {
				const amount = this.quote.payableAmount;
				return amount !== undefined && amount !== null ? amount : (this.product.salePrice || 0);
			},
			installmentAvailable() {
				return this.quote.installmentAvailable === true;
			},
			currentPaymentAmount() {
				return this.payMethod === 4 && this.installmentAvailable
					? this.quote.installmentDownPaymentAmount
					: this.payableAmount;
			},
			canSubmit() {
				return !!this.selectedStore && this.contractAccepted && !this.pricingBusy && !this.pricingFailed;
			}
		},
		onLoad(options) {
			this.productId = options.productId || options.id || '';
			this.preferredStoreId = options.storeId || '';
			this.marketingType = Number(options.marketingType || 0);
			this.marketingActivityId = options.marketingActivityId || '';
			this.loadPage();
		},
		onShow() {
			if (!this.waitingForBenefitReturn) return;
			this.waitingForBenefitReturn = false;
			if (!this.loaded || !this.selectedStore) return;
			// 权益购买成功回来后，重置券并重新按权益价筛选。
            this.legacyCouponId = '';
            this.memberCouponId = '';
            this.couponIndex = 0;
			uni.showLoading({ title: '更新权益价' });
			this.refreshPricing().then(() => {
				uni.hideLoading();
			}).catch((err) => {
				uni.hideLoading();
				this.config.Toast((err && err.message) || '权益价更新失败');
			});
		},
		methods: {
			loadPage() {
				if (!this.productId) {
					this.config.Toast('缺少商品信息');
					return;
				}
				uni.showLoading({ title: '加载中' });
				Promise.all([
					getPrivateProductDetail({ id: this.productId }),
					getPrivateProductStores({ id: this.productId })
				]).then((values) => {
					this.product = values[0].data || {};
					this.stores = values[1].data || [];
					const preferred = String(this.preferredStoreId || '');
					const index = this.stores.findIndex((item) => String(item.storeId) === preferred);
					this.storeIndex = index >= 0 ? index : 0;
					return this.refreshStoreData();
				}).then(() => {
					this.loaded = true;
					uni.hideLoading();
				}).catch((e) => {
					this.loaded = true;
					uni.hideLoading();
					this.config.Toast((e && e.message) || '确认订单加载失败');
				});
			},
			refreshStoreData() {
				if (!this.selectedStore) return Promise.resolve();
				this.selectedCoachId = '';
				this.coachIndex = 0;
				return Promise.all([this.loadCoaches(), this.refreshPricing()]);
			},
			loadCoaches() {
				this.coachesLoaded = false;
				this.coachLoadFailed = false;
				return getProductSalespeople({
					productId: this.productId
				}).then((res) => {
					this.coaches = res.data || [];
					this.coachesLoaded = true;
				}).catch(() => {
					this.coaches = [];
					this.coachesLoaded = true;
					this.coachLoadFailed = true;
				});
			},
			baseOrderParams() {
				const params = {
					productId: this.productId,
					storeId: this.selectedStore && this.selectedStore.storeId,
					quantity: 1,
					marketingType: this.marketingType
				};
				if (this.marketingActivityId) params.marketingActivityId = this.marketingActivityId;
				if (this.legacyCouponId) params.legacyCouponId = this.legacyCouponId;
				if (this.memberCouponId) params.memberCouponId = this.memberCouponId;
				return params;
			},
            async refreshPricing() {
                const version = ++this.pricingVersion;
                this.pricingBusy = true;
                this.pricingFailed = false;
                try {
                    const res = await quotePrivateOrder(this.baseOrderParams());
                    if (version !== this.pricingVersion) return;
                    const quote = res.data || {};
                    const [legacyCoupons, marketingCoupons] = this.isNormalPurchase ? await Promise.all([
                        getUsableLegacyPrivateCoupons({ productId: this.productId, storeId: this.selectedStore.storeId, amount: quote.originalAmount }),
                        getUsablePrivateCoupons({ productId: this.productId, productBizType: 1,
                            storeId: this.selectedStore.storeId, amount: quote.originalAmount, marketingType: this.marketingType })
                    ]) : [{ data: [] }, { data: [] }];
                    if (version !== this.pricingVersion) return;
                    this.couponOptions = [{ couponId: '', memberCouponId: '', label: '不使用优惠券' }]
                        .concat((legacyCoupons.data || []).map(c => ({ couponId: c.couponId, memberCouponId: '',
                            label: c.couponTitle + '（减 ¥' + this.priceText(c.discountAmount) + '）' })))
                        .concat((marketingCoupons.data || []).map(c => ({ couponId: '', memberCouponId: c.memberCouponId,
                            label: c.couponName + '（减 ¥' + this.priceText(c.calcDiscountAmount) + '）' })));
                    this.couponIndex = Math.max(0, this.couponOptions.findIndex(c =>
                        this.memberCouponId ? String(c.memberCouponId) === String(this.memberCouponId)
                            : String(c.couponId) === String(this.legacyCouponId) && !c.memberCouponId));
                    this.quote = quote;
                    if (this.payMethod === 4 && !this.installmentAvailable) this.payMethod = 1;
                } catch (err) {
                    if (version === this.pricingVersion) this.pricingFailed = true;
                    throw err;
                } finally {
                    if (version === this.pricingVersion) this.pricingBusy = false;
                }
            },
            onCouponChange(e) {
                const oldLegacyId = this.legacyCouponId;
                const oldMemberId = this.memberCouponId;
                const oldIndex = this.couponIndex;
                this.couponIndex = Number(e.detail.value || 0);
                const selected = this.couponOptions[this.couponIndex];
                this.legacyCouponId = selected.couponId;
                this.memberCouponId = selected.memberCouponId;
                this.refreshPricing().catch(err => {
                    this.legacyCouponId = oldLegacyId; this.memberCouponId = oldMemberId; this.couponIndex = oldIndex;
                    this.config.Toast((err && err.message) || '优惠券试算失败');
                });
            },
			onStoreChange(e) {
                if (this.submitting || this.pricingBusy) return;
                this.legacyCouponId = '';
                this.memberCouponId = '';
                this.couponIndex = 0;
				this.storeIndex = Number(e.detail.value || 0);
				this.benefitOptionIndex = 0;
				this.quote = {};
				uni.showLoading({ title: '更新中' });
				this.refreshStoreData().then(() => uni.hideLoading()).catch((err) => {
					uni.hideLoading();
					this.config.Toast((err && err.message) || '门店信息更新失败');
				});
			},
			onBenefitChange(e) {
				const index = Number(e.detail.value || 0);
				const option = this.benefitPurchaseOptions[index];
				if (!option || !option.vipCardId || !this.selectedStore) return;
				this.benefitOptionIndex = index;
				const store = this.selectedStore;
				let url = '/pagesA/vip_card_detail/vip_card_detail?vipCardId=' + encodeURIComponent(option.vipCardId);
				if (store.parentStoreId) url += '&storeId=' + encodeURIComponent(store.parentStoreId);
				if (store.storeId) url += '&storeAddrId=' + encodeURIComponent(store.storeId);
				this.waitingForBenefitReturn = true;
				uni.navigateTo({
					url: url,
					fail: () => {
						this.waitingForBenefitReturn = false;
						this.config.Toast('权益购买页打开失败');
					}
				});
			},
			onCoachChange(e) {
				this.coachIndex = Number(e.detail.value || 0);
				const coach = this.coachOptions[this.coachIndex];
				this.selectedCoachId = coach && coach.id ? coach.id : '';
			},
			selectPayMethod(method) {
				if (method === 4 && !this.installmentAvailable) {
					this.config.Toast('当前商品不支持分期付款');
					return;
				}
				this.payMethod = method;
			},
			toggleContract() {
				this.contractAccepted = !this.contractAccepted;
			},
			openContract() {
				uni.navigateTo({
					url: '/pagesA/agreement/agreement?type=8'
				});
			},
			submitOrder() {
				if (this.submitting || this.pricingBusy) return;
                if (this.pricingFailed) { this.config.Toast('金额加载失败，请重新进入页面'); return; }
				if (!this.contractAccepted) {
					this.config.Toast('请先阅读并同意私教课程购买合同');
					return;
				}
				if (this.payMethod === 4 && !this.installmentAvailable) {
					this.config.Toast('当前商品不支持分期付款');
					return;
				}
			this.submitting = true;
			const params = this.baseOrderParams();
			if (this.selectedCoachId) params.coachId = this.selectedCoachId;
			params.payMethod = this.payMethod;
			let pendingOrderNo = '';
			createPrivateOrder(params).then((res) => {
				const data = res.data || {};
				pendingOrderNo = data.orderNo || '';
				if (data.paid) return { paid: true };
					return this.requestWechatPay(data.payParams || {}).then(() => {
						return this.waitForWechatConfirmation(data.orderNo);
					});
				}).then((state) => {
					this.submitting = false;
					this.config.Toast(state && state.paid ? '支付成功' : '支付已提交，订单确认中');
					setTimeout(() => uni.redirectTo({ url: '/pagesA/private_order/private_order' }), 800);
			}).catch((e) => {
				const canceled = e && e.errMsg && e.errMsg.indexOf('cancel') !== -1;
				if (canceled && pendingOrderNo) {
					cancelPrivateOrder({ orderNo: pendingOrderNo }).then(() => {
						this.config.Toast('支付已取消，优惠券已退回');
						this.refreshPricing().catch(() => {});
					}).catch(err => this.config.Toast((err && err.message) || '订单取消失败，请在私教订单重试'))
						.finally(() => { this.submitting = false; });
					return;
				}
				this.submitting = false;
				this.config.Toast((e && e.message) || '下单失败');
			});
			},
			requestWechatPay(params) {
				return new Promise((resolve, reject) => {
					if (!params || !params.timeStamp || !params.nonceStr || !params.package || !params.paySign) {
						reject(new Error('微信支付参数不完整'));
						return;
					}
					uni.requestPayment({
						appId: params.appId,
						timeStamp: params.timeStamp,
						nonceStr: params.nonceStr,
						package: params.package,
						signType: params.signType,
						paySign: params.paySign,
						success: resolve,
						fail: reject
					});
				});
			},
			waitForWechatConfirmation(orderNo, attempt) {
				const current = Number(attempt || 0);
				return confirmPrivateOrderWechatPay({ orderNo }).then((res) => {
					const state = res.data || {};
					if (state.paid || current >= 4) return state;
					return this.delay(800).then(() => this.waitForWechatConfirmation(orderNo, current + 1));
				}).catch(() => {
					if (current >= 4) return { paid: false };
					return this.delay(800).then(() => this.waitForWechatConfirmation(orderNo, current + 1));
				});
			},
			delay(ms) {
				return new Promise((resolve) => setTimeout(resolve, ms));
			},
			serviceTypeText(value, capacity) {
				if (Number(value) !== 2) return '一对一';
				const cap = Number(capacity);
				return cap > 1 ? ('一对' + cap) : '一对多';
			},
			validityText(value) {
				return Number(value) === -1 ? '长期' : (Number(value || 0) + ' 天');
			},
			refundText(product) {
				if (product.refundRule) return product.refundRule;
				if (Number(product.refundType) === 1) return '未开始的课时支持按课程退款规则申请退款，已预约或已核销课时按剩余课时计算。';
				if (Number(product.refundType) === 3) return '退款需提交申请并由门店工作人员审核，实际退款金额以剩余权益为准。';
				return '购买前请确认课程和适用门店。';
			},
			priceText(value) {
				const n = Number(value);
				return isNaN(n) ? '0.00' : n.toFixed(2);
			}
		}
	}
</script>

<style lang="scss" scoped>
	page { background: #f5f5f7; }
	.confirm-page { min-height: 100vh; padding: 24rpx 24rpx 190rpx; box-sizing: border-box; background: #f5f5f7; color: #202124; }
	.product-card, .coach-panel, .info-card, .price-card, .payment-card { background: #fff; border-radius: 28rpx; }
	.product-card { display: flex; padding: 28rpx; }
	.product-cover { width: 166rpx; height: 166rpx; border-radius: 24rpx; background: #ffeadb; flex-shrink: 0; }
	.product-main { flex: 1; min-width: 0; margin-left: 24rpx; }
	.product-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16rpx; }
	.product-name { font-size: 30rpx; line-height: 42rpx; font-weight: 700; }
	.product-price { color: #ff4d16; font-size: 32rpx; font-weight: 800; white-space: nowrap; }
	.tag-row { display: flex; gap: 12rpx; margin: 16rpx 0; }
	.tag { padding: 6rpx 16rpx; border-radius: 10rpx; background: #f3f3f5; color: #777985; font-size: 22rpx; }
	.tag.primary { color: #ff5418; background: #fff0e7; }
	.product-meta { color: #7d7f89; font-size: 24rpx; line-height: 36rpx; }
	.section-title { margin: 44rpx 2rpx 20rpx; font-size: 32rpx; font-weight: 800; }
	.section-title text { color: #ff5418; font-size: 23rpx; font-weight: 600; }
	.coach-panel { min-height: 0; padding: 0 28rpx; }
	.coach-picker-row { min-height: 118rpx; display: flex; align-items: center; justify-content: space-between; gap: 24rpx; }
	.coach-picker-label { font-size: 29rpx; font-weight: 700; }
	.coach-picker-tip { margin-top: 8rpx; color: #999ba4; font-size: 23rpx; }
	.coach-picker-arrow { color: #a2a4ad; font-size: 42rpx; line-height: 1; }
	.empty-coach { padding: 0 0 22rpx; color: #999ba4; font-size: 24rpx; }
	.info-card, .price-card { margin-top: 24rpx; padding: 12rpx 28rpx; }
	.info-row, .price-row { min-height: 86rpx; display: flex; align-items: center; justify-content: space-between; gap: 30rpx; border-bottom: 1rpx solid #ececf0; font-size: 27rpx; }
	.row-label { color: #7c7e88; }
	.row-value { flex: 1; text-align: right; }
	.strong { color: #25262b; font-weight: 700; }
	.muted { color: #9b9da7; }
	.clickable:active { opacity: .65; }
	.discount { color: #ff4d16; font-weight: 700; }
	.price-row.total { min-height: 104rpx; font-weight: 800; font-size: 30rpx; }
	.price-row.total text:last-child { color: #ff4d16; font-size: 38rpx; }
	.payment-title { margin-top: 48rpx; }
	.payment-card { padding: 8rpx 28rpx; }
	.payment-row { min-height: 98rpx; display: flex; align-items: center; border-bottom: 1rpx solid #ececf0; }
	.payment-row.disabled { opacity: .45; }
	.pay-icon { width: 48rpx; height: 48rpx; border-radius: 12rpx; display: flex; align-items: center; justify-content: center; color: #fff; font-size: 22rpx; font-weight: 800; }
	.pay-icon.wechat { background: #20aa67; }
	.pay-icon.balance { background: #ff5b18; }
	.pay-icon.installment { background: #8b60ec; }
	.pay-copy { flex: 1; margin-left: 22rpx; font-size: 29rpx; font-weight: 700; }
	.pay-copy text { margin-left: 12rpx; color: #a2a4ad; font-size: 22rpx; font-weight: 500; }
	.installment-preview { margin: 0 24rpx 22rpx; padding: 16rpx 20rpx; background: #F7F4FF; border-radius: 14rpx; }
	.installment-preview > view { display: flex; min-height: 48rpx; align-items: center; color: #666; font-size: 22rpx; }
	.installment-preview > view text:first-child { width: 120rpx; color: #513a89; font-weight: 700; }
	.installment-preview > view text:nth-child(2) { flex: 1; }
	.installment-preview > view text:last-child { color: #513a89; font-weight: 700; }
	.installment-note { display: block; margin-top: 8rpx; color: #999; font-size: 20rpx; }
	.radio { width: 38rpx; height: 38rpx; border: 4rpx solid #d3d5dc; border-radius: 50%; box-sizing: border-box; display: flex; align-items: center; justify-content: center; color: #fff; font-size: 22rpx; }
	.radio.checked { border-color: #ff5418; background: #ff5418; }
	.no-border { border-bottom: 0; }
	.refund-tip { display: flex; gap: 16rpx; padding: 28rpx 10rpx; color: #858791; font-size: 23rpx; line-height: 36rpx; }
	.shield { color: #9ca0aa; font-size: 32rpx; }
	.contract-consent { display: flex; padding: 0 10rpx 30rpx; align-items: flex-start; color: #858791; font-size: 23rpx; line-height: 34rpx; }
	.contract-check { width: 32rpx; height: 32rpx; margin: 1rpx 14rpx 0 0; display: flex; flex-shrink: 0; align-items: center; justify-content: center; color: #FFF; border: 2rpx solid #B8BBC3; border-radius: 50%; box-sizing: border-box; font-size: 22rpx; }
	.contract-check.checked { border-color: #FF5418; background: #FF5418; }
	.contract-copy { flex: 1; }
	.contract-link { color: #E15B00; }
	.bottom-bar { position: fixed; z-index: 20; left: 0; right: 0; bottom: 0; padding: 20rpx 28rpx calc(20rpx + env(safe-area-inset-bottom)); display: flex; align-items: center; background: rgba(255,255,255,.98); box-shadow: 0 -8rpx 30rpx rgba(0,0,0,.06); }
	.bottom-amount { flex: 1; color: #7b7d87; font-size: 22rpx; }
	.bottom-amount view { margin-top: 4rpx; color: #ff4d16; font-size: 38rpx; font-weight: 800; }
	.submit-btn { width: 330rpx; height: 86rpx; border-radius: 46rpx; display: flex; align-items: center; justify-content: center; color: #fff; background: linear-gradient(90deg, #ff721a, #ff4b0a); font-size: 30rpx; font-weight: 800; }
	.submit-btn.disabled { opacity: .45; }
</style>
