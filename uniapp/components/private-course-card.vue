<template>
	<view class="course-card" @click="$emit('select', item)">
		<image class="course-cover" :src="item.coverUrl || '/static/image/card_bg.png'" mode="aspectFill"></image>
		<view class="course-content">
			<view class="course-name ellipsis">{{ item.productName }}</view>
			<view class="tag-row">
				<text class="tag primary">{{ courseKindText(item) }}</text>
				<text class="tag">{{ serviceTypeText(item.serviceType, item.bookingCapacity) }}</text>
			</view>
			<view class="course-meta">
				<text v-if="Number(item.lessonLimitType) === 2">不限总课次 · </text><text v-else-if="Number(item.lessonCountVisible) !== 0">{{ item.lessonCount || 0 }} 课时 · </text>单次 {{ item.durationMinutes || 0 }} 分钟 · {{ validityText(item.validityDays) }}
			</view>
			<view class="store-text ellipsis">适用门店：{{ item.storeNames || '进入详情查看' }}</view>
			<view class="price-row">
				<text class="price-label">{{ hasBenefitPrice(item) ? '权益价' : '课程价' }}</text>
				<text class="currency">¥</text>
				<text class="price">{{ priceText(hasBenefitPrice(item) ? item.benefitPrice : item.salePrice) }}</text>
				<text class="origin-price" v-if="showOrigin(item)">¥{{ priceText(item.salePrice) }}</text>
				<view class="buy-btn" :class="{ disabled: !canBuy(item) }" @click.stop="buyOrView(item)">
					{{ buyButtonText(item) }}
				</view>
			</view>
		</view>
	</view>
</template>

<script>
export default {
	props: { item: { type: Object, required: true } },
	methods: {
		buyOrView(item) {
			if (this.isUpcoming(item)) {
				this.config.Toast('课程尚未开售');
				return;
			}
			if (this.isSoldOut(item)) {
				this.config.Toast('当前课程已售罄');
				return;
			}
			this.$emit('select', item);
		},
		courseKindText(item) {
			if (item.typeName === '团课' || item.typeName === '小班课') return '小班课';
			if (item.typeName === '体验服务' || item.typeName === '体验课') return '体验课';
			if (item.typeName === '伴练服务' || item.typeName === '伴练') return '伴练';
			return '私教';
		},
		serviceTypeText(value, capacity) {
			if (Number(value) !== 2) return '一对一';
			const cap = Number(capacity);
			return cap > 1 ? ('一对' + cap) : '一对多';
		},
		validityText(value) {
			return Number(value) === -1 ? '长期有效' : '有效期 ' + Number(value || 0) + ' 天';
		},
		priceText(value) {
			const n = Number(value);
			return isNaN(n) ? '0' : (Number.isInteger(n) ? String(n) : n.toFixed(2));
		},
		hasBenefitPrice(item) {
			const value = item && item.benefitPrice;
			return value !== null && value !== undefined && String(value).trim() !== '' && !isNaN(Number(value));
		},
		showOrigin(item) {
			return this.hasBenefitPrice(item) && Number(item.salePrice) > Number(item.benefitPrice);
		},
		isSoldOut(item) {
			const stock = item.saleStock;
			// 后端 sale_stock 为 NULL 时表示不限量，响应序列化后可能是空字符串。
			if (stock === null || stock === undefined || String(stock).trim() === '') return false;
			return Number(item.soldCount || 0) >= Number(stock);
		},
		isUpcoming(item) {
			if (!item.listingAt) return false;
			const value = typeof item.listingAt === 'string' ? item.listingAt.replace(/-/g, '/') : item.listingAt;
			const time = new Date(value).getTime();
			return !isNaN(time) && time > Date.now();
		},
		canBuy(item) {
			return !this.isSoldOut(item) && !this.isUpcoming(item);
		},
		buyButtonText(item) {
			if (this.isSoldOut(item)) return '已售罄';
			if (this.isUpcoming(item)) return '待开售';
			return '去购买';
		}
	}
}
</script>

<style lang="scss" scoped>
	.course-card { position: relative; display: flex; min-height: 250rpx; margin-bottom: 20rpx; padding: 22rpx; border-radius: 24rpx; background: #FFF; box-shadow: 0 8rpx 28rpx rgba(35, 36, 42, .05); box-sizing: border-box; }
	.course-cover { width: 196rpx; height: 224rpx; flex-shrink: 0; border-radius: 20rpx; background: #F0F0F0; }
	.course-content { flex: 1; min-width: 0; margin-left: 22rpx; }
	.ellipsis { overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
	.course-name { color: #22232A; font-size: 30rpx; line-height: 42rpx; font-weight: 800; }
	.benefit-price-inline { flex-basis: 100%; margin-top: 5rpx; color: #858994; font-size: 20rpx; }
	.tag-row { display: flex; margin-top: 12rpx; overflow: hidden; }
	.tag { flex-shrink: 0; margin-right: 8rpx; padding: 5rpx 12rpx; border-radius: 8rpx; background: #F2F2F4; color: #777984; font-size: 20rpx; line-height: 26rpx; }
	.tag.primary { background: #FFF0E7; color: #FF541A; }
	.course-meta { margin-top: 12rpx; color: #84858E; font-size: 22rpx; line-height: 32rpx; }
	.store-text { margin-top: 5rpx; color: #A0A1A9; font-size: 21rpx; line-height: 30rpx; }
	.price-row { position: relative; display: flex; flex-wrap: wrap; min-height: 64rpx; margin-top: 12rpx; padding-right: 126rpx; align-items: center; }
	.price-label { margin-right: 8rpx; padding: 4rpx 8rpx; border-radius: 7rpx; background: #FF541A; color: #FFF; font-size: 18rpx; }
	.currency { margin-right: 4rpx; color: #F54718; font-size: 22rpx; font-weight: 800; }
	.price { color: #F54718; font-size: 38rpx; font-weight: 900; }
	.origin-price { margin-left: 8rpx; color: #B1B2B9; font-size: 20rpx; text-decoration: line-through; }
	.buy-btn { position: absolute; right: 0; bottom: 0; display: flex; min-width: 118rpx; height: 58rpx; margin-left: auto; padding: 0 16rpx; align-items: center; justify-content: center; border-radius: 29rpx; background: #FF541A; color: #FFF; font-size: 23rpx; font-weight: 700; box-sizing: border-box; }
	.buy-btn.disabled { background: #C9CAD0; }
</style>
