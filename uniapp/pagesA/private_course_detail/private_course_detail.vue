<template>
	<view class="detail-page" v-if="loaded">
		<view class="hero-wrap">
			<image class="hero" :src="product.coverUrl || fallbackCover" mode="aspectFill"></image>
			<view class="hero-mask"></view>
			<view class="hero-label">私教课程</view>
		</view>

		<view class="price-card">
			<view class="price-main">
				<text class="price-label">{{ Number(marketingType) !== 0 ? (quote.marketingActivityName || '活动价') : '课程价' }}</text>
				<text class="price-symbol">¥</text>
				<text class="price-number">{{ priceText(currentPrice) }}</text>
				<text class="origin" v-if="Number(product.originalPrice) > Number(currentPrice)">原价 ¥{{ priceText(product.originalPrice) }}</text>
			</view>
			<view class="price-meta">
				<text v-if="Number(product.lessonLimitType) === 2">不限总课次 · </text><text v-else-if="isLessonCountVisible">{{ product.lessonCount || 0 }} 课时 · </text>{{ validityText(product.validityDays) }}有效
			</view>
			<view class="discount" v-if="Number(quote.discountAmount) > 0">已优惠 ¥{{ priceText(quote.discountAmount) }}</view>
			<view class="benefit-offer" v-if="showBenefitOffer">持有对应权益卡可享权益价 ¥{{ priceText(product.benefitPrice) }}</view>
		</view>

		<view class="course-summary">
			<view class="title">{{ product.productName || '私教课程' }}</view>
			<view class="subtitle">{{ product.productSubtitle || product.productIntro || '专业私教课程' }}</view>
			<view class="tag-row">
				<text class="tag tag-primary">{{ product.typeName || '私教课程' }}</text>
				<text class="tag">{{ serviceTypeText(product.serviceType, product.bookingCapacity) }}</text>
				<text class="tag" v-if="product.categoryName">{{ product.categoryName }}</text>
			</view>
		</view>

		<view class="section info-card">
			<view class="info-row" v-if="Number(product.lessonLimitType) === 2"><text>课次规则</text><text>有效期内不限总课次</text></view>
			<view class="info-row" v-else-if="isLessonCountVisible"><text>课时数量</text><text>{{ product.lessonCount || 0 }} 节</text></view>
			<view class="info-row"><text>单次时长</text><text>{{ product.durationMinutes || 0 }} 分钟 / 节</text></view>
			<view class="info-row"><text>有效期</text><text>{{ validityDetailText(product.validityDays) }}</text></view>
			<view class="info-row store-info-row">
				<text>适用门店</text>
				<text>{{ product.storeNames || (selectedStore && selectedStore.storeName) || '暂无可用门店' }}</text>
			</view>
		</view>

		<view class="section">
			<view class="section-title">购买选择</view>
			<picker :range="stores" range-key="storeName" :value="storeIndex" @change="onStoreChange">
				<view class="picker-row">
					<text class="label">购买门店</text>
					<view class="picker-value">{{ selectedStore ? selectedStore.storeName : '暂无可用门店' }} <text>›</text></view>
				</view>
			</picker>
			<view class="store-address" v-if="selectedStore">{{ selectedStore.storeAddress || '门店详情请咨询客服' }}</view>
		</view>

		<view class="section" v-if="product.targetDesc">
			<view class="section-title">课程简介</view>
			<view class="paragraph">{{ product.targetDesc }}</view>
		</view>

		<view class="section">
			<view class="section-title">课程详情</view>
			<rich-text v-if="product.productDetail" :nodes="product.productDetail"></rich-text>
			<view class="paragraph" v-else>{{ product.productIntro || '暂无更多详情' }}</view>
		</view>

		<view class="section gift-section" v-if="Number(product.groupBenefitEnabled) === 1">
			<view class="section-title">附赠团课权益</view>
			<view class="gift-card">
				<view class="gift-icon">礼</view>
				<view class="gift-content">
					<view>赠送团课 {{ product.groupBenefitGiftCount || 0 }} 次</view>
					<text>权益有效期 {{ product.groupBenefitValidityDays || 0 }} 天</text>
				</view>
			</view>
		</view>

		<view class="section">
			<view class="section-title">预约与取消</view>
			<view class="notice-list">
				<view><text>·</text>最晚需提前 {{ product.latestBookingHours || 0 }} 小时预约</view>
				<view><text>·</text>请在开课前 {{ product.latestFreeCancelHours || 0 }} 小时以外取消</view>
				<view><text>·</text>{{ Number(product.noShowDeduct) === 1 ? '爽约将扣除 1 节课' : '爽约不扣课' }}</view>
			</view>
		</view>

		<view class="section">
			<view class="section-title">退款说明</view>
			<view class="paragraph refund-text">{{ refundText(product) }}</view>
		</view>

		<view class="bottom-bar">
			<view class="pay-info">
				<text>应付</text>
				<view>¥{{ priceText(currentPrice) }}</view>
			</view>
			<view class="pay-btn" :class="{ disabled: submitting || !stores.length || isUpcoming }" @click="buyNow">
				{{ submitting ? '处理中...' : (isUpcoming ? '待开售' : '立即购买') }}
			</view>
		</view>
	</view>
</template>

<script>
	import {
		getPrivateProductDetail,
		getPrivateProductStores,
		quotePrivateOrder
	} from '@/api/private-training.js'

	export default {
		data() {
			return {
				productId: '',
				preferredStoreId: '',
				marketingType: 0,
				marketingActivityId: '',
				product: {},
				stores: [],
				storeIndex: 0,
				quote: {},
				loaded: false,
				submitting: false,
				fallbackCover: '/static/image/card_bg.png'
			}
		},
		computed: {
			isLessonCountVisible() {
				// 兼容后端升级前未返回该字段的情况：只有明确配置为 0 时才隐藏。
				return Number(this.product.lessonCountVisible) !== 0;
			},
			selectedStore() {
				return this.stores[this.storeIndex] || null;
			},
			currentPrice() {
				if (this.quote.payableAmount !== undefined && this.quote.payableAmount !== null) {
					return this.quote.payableAmount;
				}
				return this.product.salePrice || 0;
			},
			showBenefitOffer() {
				const price = this.product.benefitPrice;
				return price !== null && price !== undefined && String(price).trim() !== '' &&
					!isNaN(Number(price)) && Number(this.currentPrice) > Number(price);
			},
			isUpcoming() {
				if (!this.product.listingAt) return false;
				const value = typeof this.product.listingAt === 'string' ? this.product.listingAt.replace(/-/g, '/') : this.product.listingAt;
				const time = new Date(value).getTime();
				return !isNaN(time) && time > Date.now();
			}
		},
		onLoad(options) {
			this.productId = options.id || options.productId || '';
			this.preferredStoreId = options.storeId || '';
			this.marketingType = Number(options.marketingType || 0);
			this.marketingActivityId = options.marketingActivityId || '';
			this.loadPage();
		},
		onShow() {
			if (this.loaded && this.isLoggedIn() && this.selectedStore && !this.quote.payableAmount) {
				this.refreshPricing();
			}
		},
		methods: {
			loadPage() {
				if (!this.productId) {
					this.config.Toast('缺少商品信息');
					return;
				}
				uni.showLoading({ title: '加载中' });
				getPrivateProductDetail({ id: this.productId }).then((res) => {
					this.product = res.data || {};
					return getPrivateProductStores({ id: this.productId });
				}).then((res) => {
					this.stores = res.data || [];
					const preferred = String(this.preferredStoreId || '');
					const index = this.stores.findIndex((item) => String(item.storeId) === preferred);
					this.storeIndex = index >= 0 ? index : 0;
					this.loaded = true;
					uni.hideLoading();
					if (this.isLoggedIn() && this.selectedStore) this.refreshPricing();
				}).catch((e) => {
					uni.hideLoading();
					this.loaded = true;
					this.config.Toast((e && e.message) || '商品加载失败');
				});
			},
			isLoggedIn() {
				return !!uni.getStorageSync('token');
			},
			baseOrderParams() {
				const params = {
					productId: this.productId,
					storeId: this.selectedStore && this.selectedStore.storeId,
					quantity: 1,
					marketingType: this.marketingType
				};
				if (this.marketingActivityId) params.marketingActivityId = this.marketingActivityId;
				return params;
			},
			refreshPricing() {
				if (!this.selectedStore || !this.isLoggedIn()) return Promise.resolve();
				return quotePrivateOrder(this.baseOrderParams()).then((res) => {
					this.quote = res.data || {};
				}).catch((e) => {
					this.config.Toast((e && e.message) || '价格试算失败');
				});
			},
			onStoreChange(e) {
				this.storeIndex = Number(e.detail.value || 0);
				this.quote = {};
				if (this.isLoggedIn()) this.refreshPricing();
			},
			buyNow() {
				if (this.submitting || !this.stores.length) return;
				if (this.isUpcoming) {
					this.config.Toast('课程尚未开售');
					return;
				}
				if (!this.isLoggedIn()) {
					this.config.Toast('请先登录');
					setTimeout(() => uni.navigateTo({ url: '/pagesA/login/login' }), 800);
					return;
				}
				if (!this.selectedStore) {
					this.config.Toast('请选择门店');
					return;
				}
					const query = [
						'productId=' + encodeURIComponent(this.productId),
						'storeId=' + encodeURIComponent(this.selectedStore.storeId),
						'marketingType=' + encodeURIComponent(this.marketingType)
					];
					if (this.marketingActivityId) {
						query.push('marketingActivityId=' + encodeURIComponent(this.marketingActivityId));
					}
					uni.navigateTo({
						url: '/pagesA/private_order_confirm/private_order_confirm?' + query.join('&')
					});
				},
			serviceTypeText(value, capacity) {
				if (Number(value) !== 2) return '一对一';
				const cap = Number(capacity);
				return cap > 1 ? ('一对' + cap) : '一对多';
			},
			validityText(value) {
				return Number(value) === -1 ? '长期' : (Number(value || 0) + '天');
			},
			validityDetailText(value) {
				return Number(value) === -1 ? '购买后长期有效' : ('购买后 ' + Number(value || 0) + ' 天内有效');
			},
			refundText(product) {
				if (product.refundRule) return product.refundRule;
				if (Number(product.refundType) === 1) return '本课程支持退款，具体条件以门店审核为准。';
				if (Number(product.refundType) === 3) return '本课程退款需提交申请并由工作人员审核。';
				return '本课程不支持退款，购买前请确认课程和适用门店。';
			},
			priceText(value) {
				const n = Number(value);
				return isNaN(n) ? '0.00' : n.toFixed(2);
			}
		}
	}
</script>

<style lang="scss" scoped>
	page { background: #F5F5F7; }
	.detail-page { min-height: 100vh; padding-bottom: 170rpx; background: #F5F5F7; color: #202124; }
	.hero-wrap { position: relative; height: 430rpx; overflow: hidden; background: linear-gradient(135deg, #FFE5D0, #FFF5EC); }
	.hero { width: 100%; height: 100%; }
	.hero-mask { position: absolute; left: 0; right: 0; bottom: 0; height: 130rpx; background: linear-gradient(transparent, rgba(0,0,0,.16)); }
	.hero-label { position: absolute; left: 28rpx; bottom: 28rpx; padding: 9rpx 18rpx; color: #FFF; background: rgba(255,86,22,.92); border-radius: 22rpx; font-size: 22rpx; }
	.price-card { position: relative; z-index: 2; margin: -34rpx 24rpx 0; padding: 26rpx 28rpx; background: #FFF; border-radius: 24rpx; box-shadow: 0 10rpx 30rpx rgba(30,30,30,.08); }
	.price-main { display: flex; align-items: baseline; flex-wrap: wrap; }
	.price-label { margin-right: 14rpx; padding: 6rpx 12rpx; color: #FFF; background: #FF571A; border-radius: 8rpx; font-size: 21rpx; }
	.price-symbol { color: #FF4F13; font-size: 27rpx; font-weight: 800; }
	.price-number { color: #FF4F13; font-size: 50rpx; font-weight: 900; }
	.price-meta { position: absolute; right: 28rpx; top: 42rpx; color: #72747C; font-size: 23rpx; }
	.origin { margin-left: 16rpx; color: #A3A5AD; font-size: 22rpx; text-decoration: line-through; }
	.discount { margin-top: 8rpx; color: #FF571A; font-size: 22rpx; }
	.benefit-offer { margin-top: 8rpx; color: #E15B00; font-size: 22rpx; }
	.course-summary { padding: 36rpx 30rpx 12rpx; }
	.title { font-size: 38rpx; line-height: 52rpx; color: #202124; font-weight: 900; }
	.subtitle { margin-top: 12rpx; color: #7E8089; font-size: 25rpx; line-height: 38rpx; }
	.tag-row { display: flex; flex-wrap: wrap; margin-top: 22rpx; }
	.tag { margin: 0 14rpx 10rpx 0; padding: 7rpx 16rpx; color: #777A84; background: #ECEDEF; border-radius: 8rpx; font-size: 22rpx; }
	.tag-primary { color: #FF571A; background: #FFF0E7; }
	.section { margin: 20rpx 24rpx; padding: 28rpx; background: #FFF; border-radius: 22rpx; }
	.section-title { padding-left: 15rpx; border-left: 6rpx solid #FF571A; color: #222; font-size: 30rpx; font-weight: 800; }
	.section > .section-title { margin-bottom: 26rpx; }
	.info-card { padding-top: 8rpx; padding-bottom: 8rpx; }
	.info-row { display: flex; min-height: 84rpx; align-items: center; border-bottom: 1rpx solid #EEEFF2; font-size: 25rpx; }
	.info-row:last-child { border-bottom: none; }
	.info-row text:first-child { width: 170rpx; color: #7A7C85; }
	.info-row text:last-child { flex: 1; color: #24252A; text-align: right; font-weight: 600; }
	.store-info-row { padding: 18rpx 0; align-items: flex-start; }
	.store-info-row text:last-child { line-height: 38rpx; }
	.picker-row { display: flex; min-height: 80rpx; align-items: center; border-bottom: 1rpx solid #EEE; }
	.label { color: #555; font-size: 26rpx; }
	.picker-value { flex: 1; margin-left: 30rpx; color: #222; text-align: right; font-size: 26rpx; }
	.picker-value text { margin-left: 12rpx; color: #AAA; font-size: 34rpx; }
	.store-address { padding: 15rpx 0 20rpx; color: #999; font-size: 22rpx; border-bottom: 1rpx solid #EEE; }
	.paragraph { color: #666; font-size: 26rpx; line-height: 44rpx; white-space: pre-wrap; }
	.gift-card { display: flex; padding: 24rpx; align-items: center; background: linear-gradient(135deg, #FFF6EE, #FFEBDD); border: 1rpx solid #FFD1B5; border-radius: 18rpx; }
	.gift-icon { width: 72rpx; height: 72rpx; display: flex; align-items: center; justify-content: center; color: #FF571A; background: #FFF; border-radius: 18rpx; font-size: 27rpx; font-weight: 800; }
	.gift-content { margin-left: 20rpx; color: #8B441E; font-size: 27rpx; font-weight: 800; }
	.gift-content text { display: block; margin-top: 8rpx; color: #AA765A; font-size: 21rpx; font-weight: 400; }
	.notice-list { color: #666970; font-size: 24rpx; line-height: 46rpx; }
	.notice-list text { margin-right: 14rpx; color: #FF571A; font-weight: 900; }
	.refund-text { padding: 20rpx; background: #F7F7F9; border-radius: 14rpx; }
	.bottom-bar { position: fixed; z-index: 20; left: 0; right: 0; bottom: 0; display: flex; height: 120rpx; padding: 14rpx 24rpx calc(14rpx + env(safe-area-inset-bottom)); align-items: center; background: #FFF; box-shadow: 0 -4rpx 18rpx rgba(0,0,0,.07); box-sizing: content-box; }
	.pay-info { flex: 1; color: #999; font-size: 22rpx; }
	.pay-info view { margin-top: 4rpx; color: #E15B00; font-size: 38rpx; font-weight: 900; }
	.pay-btn { width: 330rpx; height: 88rpx; display: flex; align-items: center; justify-content: center; color: #FFF; background: linear-gradient(90deg, #FF7C31, #FF4D0B); border-radius: 44rpx; font-size: 30rpx; font-weight: 800; }
	.pay-btn.disabled { opacity: .5; }
</style>
