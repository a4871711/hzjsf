<template>
	<view class="coupon">
		<uv-alert type="error" description="提示：发放优惠券时，请核对信息后在发放!" fontSize="13"/>
		
		<jueliList v-model:dataList="dataList" :queryFunc="getCouponList" :searchData="searchData" :scrollY="true">
			
			<!-- <template #search>
				<view class="sticky">
					<uv-search placeholder="请输入优惠券名称" v-model="keyword"></uv-search>
				</view>
			</template> -->
			
			<view class="coupon-item" v-for="(item, index) in dataList" :key="index">
				<view class="coupon-top flx_between">
					<view class="flx">
						<image :src="couponImage"></image>
						{{item['couponTitle']}}
					</view>
					<uv-button type="primary" text="发放优惠券" color="#E95624" @click="goSend(item)"></uv-button>
				</view>
				<view class="coupon-bottom">
					<view class="coupon-info flx_between">
						<text>优惠金额：{{item['couponPrice']}}元</text>
						<text>使用门槛：{{item['limitPrice']}}元</text>
						<text>有效天数：{{item['validity']}}天</text>
					</view>
					<view class="coupon-store">
						可用门店：
						<text v-for="(v, i) in item['storeList']" :key="i">{{v['storeName']}}；</text>
						<text v-if="item['storeList'].length == 0">----</text>
					</view>
				</view>
			</view>
		</jueliList>
	</view>
</template>

<script setup>
	import { ref } from 'vue';
	import couponImage from '../../src-assets/coupon.png'
	import { getCouponList } from '@/http/api.js'
	
	// const keyword = ref('')
	const searchData = ref({
		couponStatus: 1,
		couponTitle: '',
		limit: 10,
	})
	
	const dataList = ref([])
	
	function goSend(item) {
		uni.navigateTo({
			url: `/pagesA/sendCoupon/sendCoupon?title=${encodeURIComponent(item['couponTitle'] || '')}&id=${item['sysCouponId']}`
		})
	}
</script>

<style lang="less" scoped>
	:deep(.uv-button.data-v-ae8e42c7) {
		height: 34px;
		border-radius: 6px;
	}
	
	.coupon-item{
		margin: 30rpx;
		background: #fff;
		font-size: 25rpx;
		color: #333;
		padding: 32rpx 26rpx;
		border-radius: 20rpx;
	}
	
	.coupon-top{
		padding-bottom: 16rpx;
		border-bottom: 1rpx solid #EEEEEE;
		font-size: 30rpx;
		font-weight: bold;
	}
	
	.coupon-top>view>image{
		width: 40rpx;
		height: 30rpx;
		margin-right: 20rpx;
	}
	
	.coupon-bottom{
		padding-top: 30rpx;
	}
	
	.coupon-store{
		margin-top: 26rpx;
	}
</style>
