<template>
	<view class="vip-card">
		<view class="item flex_col_center" v-for="(item, index) in cardList" :key="index"
			@click="config.path('/pagesA/card_renewal/card_renewal?id='+storeId+'&fitCardId='+ item.fitCardId)">
			<!-- <view class="item-title">{{item.autoPay != 0 ?'连续包':''}}{{item.ctName}}</view> -->
			<view class="item-title">{{item.cardName||'--'}}</view>
			<view class="price">
				<text class="text">¥</text>{{item.salePrice != null ? item.salePrice : (item.isNewUser==1?(item.newUserPrice || item.cardPrice):item.cardPrice) }}
			</view>
			<view v-if="item.isStudent === true && Number(item.studentPrice) > 0" class="student-price">{{item.studentPriceApplied ? '学生价' : ('学生价 ¥' + item.studentPrice)}}</view>
			<view class="btn flex_1">立即抢购</view>
		</view>
	</view>
</template>

<script>
	export default {
		name: "vip-card",
		props: {
			cardList: {
				type: Array,
				default: []
			},
			storeId: {
				type: String,
				default: 0
			},
		},
		data() {
			return {

			};
		}
	}
</script>

<style lang="scss" scoped>
	.student-price { font-size: 22rpx; color: #E15B00; margin-bottom: 10rpx; }
	.vip-card {
		display: flex;

		.item {
			width: 32%;
				min-height: 302rpx;
				padding: 24rpx 8rpx;
			background: #FBE7D9;
			border-radius: 20rpx;
			box-sizing: border-box;
			margin-right: 15rpx;

			.item-title {
				font-size: 30rpx;
				color: #333333;
				font-weight: 500;
			}

			.price {
				font-weight: 800;
				font-size: 60.65rpx;
				color: #E15B00;
				line-height: 34rpx;
					margin-top: 30rpx;
					margin-bottom: 24rpx;

				.text {
					font-size: 30.32rpx;
				}
			}

			.btn {
				width: 144rpx;
				height: 46rpx;
				background: #E15B00;
				border-radius: 23rpx;
				font-size: 24rpx;
				color: #FFFFFF;
			}
		}
	}
</style>
