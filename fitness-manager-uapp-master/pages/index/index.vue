<template>
	<jueliHeader>
		<template #left>
			<view class="flx" @click="popup.open()" v-if="checkEnv('sys:store:list')">
				<text style="margin-right: 15rpx;">{{store['storeName']}}</text>
				<uv-icon name="arrow-down-fill" color="#333" size="14"></uv-icon>
			</view>
		</template>
	</jueliHeader>
	
	<view class="content">
		<jueliDatePicker ref="jueliPicker" v-model:date="searchData['sdate']" :customList="customList"
		@change="changeFunc" @onCustomChange="customChange" :showDate="shouDate" :showTime="showTime"/>
		
		<view class="statistic-box">
			<view class="top-count flx_around">
				<view class="count-item" v-if="searchData['cardName'] == 0">
					<view class="number f5_bold">
						<text>{{storeStatus['total'] || 0}}</text>
						<text class="string">元</text>
					</view>
					<view class="string">营业额</view>
				</view>
				<template v-if="searchData['cardName'] == 1">
					<view class="count-item">
						<view class="number f5_bold">
							<text>{{ticketStatus['coupon'] ? ticketStatus['coupon']['meituan'] : 0}}</text>
							<text class="string">张</text>
						</view>
						<view class="string">美团核销</view>
					</view>
					<view class="count-item">
						<view class="number f5_bold">
							<text>{{ticketStatus['coupon'] ? ticketStatus['coupon']['douyin'] : 0}}</text>
							<text class="string">张</text>
						</view>
						<view class="string">抖音核销</view>
					</view>
				</template>
				<template v-if="searchData['cardName'] == 2">
					<!-- <view class="count-item">
						<view class="number f5_bold">
							<text>29999999</text>
							<text class="string">%</text>
						</view>
						<view class="string">当月签约</view>
					</view> -->
					<view class="count-item">
						<view class="number f5_bold">
							<text>{{userStatus['all'] || 0}}</text>
							<text class="string">%</text>
						</view>
						<view class="string">总签约</view>
					</view>
				</template>
			</view>
			
			<view class="count-bottom wrap flx_around">
				<template v-if="searchData['cardName'] == 0">
					<view class="count-item" v-for="(item, index) in storeStatus['data']" :key="index">
						<view class="number f_28_bold">{{item['moneyTotal']}}元</view>
						<view class="f_24">{{item['cardName']||'----'}} <text v-if="item['autoPay'] > 0">(自动续费)</text> </view>
					</view>
				</template>
				<template v-if="searchData['cardName'] == 1">
					<view class="count-item" v-for="(item, index) in ticketStatus['data']" :key="index">
						<view class="number f_28_bold">{{item['newTotal']}}</view>
						<view class="f_24">在籍总卡量：{{item['buyTotal']}}</view>
						<view class="f_24">{{item['cardName']}}</view>
					</view>
				</template>
				<template v-if="searchData['cardName'] == 2">
					<view class="count-item">
						<view class="number f_28_bold">{{userStatus['userCount'] || 0}}</view>
						<view class="f_24">总会员量</view>
					</view>
					<view class="count-item">
						<view class="number f_28_bold">{{userStatus['cardCount'] || 0}}</view>
						<view class="f_24">在籍会员量</view>
					</view>
					<view class="count-item">
						<view class="number f_28_bold">{{userStatus['cardReNewCount'] || 0}}</view>
						<view class="f_24">续费会员量</view>
					</view>
				</template>
			</view>
		</view>
	</view>
	
	<view class="coupon flx_center" @click="goCoupon" v-if="user['type'] != 2 && checkEnv('sys:store:list,sys:sysCoupon:send')">
		<image src="/static/coupon.png" style="width: 40rpx;height: 30rpx;margin-right: 20rpx;"></image>
		<text style="margin-right: auto;">发放优惠券</text>
		<uv-icon name="arrow-right" color="#333" size="14"></uv-icon>
	</view>
	
	<view class="logout" @click="logout">退出登录</view>
	
	<uv-popup ref="popup" mode="top" round="26">
		<view class="store-list">
			<jueliHeader />
			<uv-list>
				<uv-list-item v-for="(item, index) in storeList" :key="index">
					<view class="flx_between store-item" @click="selectStore(item)">
						<text>{{item['storeName']}}</text>
						<image src="/static/select.png" style="width: 32rpx;height: 24rpx;" v-if="store['storeId'] == item['storeId']"/>
					</view>
				</uv-list-item>
				<view v-if="storeList.length == 0" style="text-align: center;color: #999;"> 暂无数据~ </view>
			</uv-list>
		</view>
	</uv-popup>
</template>

<script setup>
	import { ref } from 'vue';
	import dayjs from 'dayjs'
	import { onLoad, onShow } from '@dcloudio/uni-app'
	import { getStatistic, getStoreList, getTicket, getUserStatistic } from '@/http/api.js'
	import { checkEnv } from '../../util/jueli';
	
	const user = uni.getStorageSync('user')
	
	const jueliPicker = ref()
	const popup = ref()
	const shouDate = ref(true)
	const showTime = ref(true)
	
	const customList = [
		{label: '营业数据', type: 0, show: checkEnv('sys:store:storeStats')},
		{label: '卡类/团购', type: 1, show: checkEnv('sys:sysCoupon:tungouCouponCheck')},
		{label: '门店会员', type: 2, show: checkEnv('sys:store:storemember,sys:incomepaydetail:list')}
	]
	
	const storeList = ref([])
	const storeSearch = {page: 1, limit: 200, storeName: '', storePhone: '', status: 1}
	const store = ref({
		storeName: '全部'
	})
	
	const searchData = ref({
		storeAddressId: '',
		sdate: dayjs().format('YYYY-MM-DD 00:00:00'),
		edate: dayjs().format('YYYY-MM-DD 23:59:59'),
		cardName: 0
	})
	
	const userStatus = ref({})
	const storeStatus = ref({})
	const ticketStatus = ref({})
	
	onLoad(() => {
		getStoreList(storeSearch).then(res => {
			storeList.value = res.list
			store.value = res.list[0]
			searchData.value['storeAddressId'] = store.value['storeAddrId']
			
			statisticChange(searchData.value['cardName'])
		})
	})
	
	onShow(() => {})
	
	function logout() {
		uni.showModal({
			title: '确定',
			content: '确定退出当前账号吗？',
			confirmColor: '#E95624',
			complete: e => {
				if(e.confirm) {
					uni.removeStorageSync('token')
					uni.removeStorageSync('user')
					uni.navigateTo({
						url: '/pages/login/login'
					})
				}
			}
		})
	}
	
	function statisticChange(type) {
		let search = JSON.parse(JSON.stringify(searchData.value))
		delete search['cardName']
		switch(type){
			case 0:
				getStatistic(search).then(res => storeStatus.value = res)
				break
			case 1:
				getTicket(search).then(res => {
					ticketStatus.value = res
				})
				break
			case 2:
				getUserStatistic({storeAddressId: search['storeAddressId']}).then(res => {
					userStatus.value = res
					userStatus.value['all'] = res['userCount'] > 0 ? ((res['cardCount'] / res['userCount']) * 100).toFixed(2) : 0
				})
				break
			default:
				break
		}
	}
	
	function changeFunc(date) {
		if(typeof date == 'string' && date.indexOf('_') > -1) {
			searchData.value.sdate = date.split('_')[0]
			searchData.value.edate = date.split('_')[1]
		}else{
			searchData.value.sdate = date.s
			searchData.value.edate = date.e
		}
		
		if(searchData.value['cardName'] == 2) return
		
		statisticChange(searchData.value['cardName'])
	}
	
	function customChange(e) {
		if(e.type == 2) {
			shouDate.value = false
			showTime.value = false
		}else{
			shouDate.value = true
			showTime.value = true
		}
		searchData.value['cardName'] = e.type
		statisticChange(searchData.value['cardName'])
	}
	
	function selectStore(item) {
		store.value = item
		searchData.value['storeAddressId'] = item['storeAddrId']
		statisticChange(searchData.value['cardName'])
		popup.value.close()
	}
	
	function goCoupon() {
		uni.navigateTo({
			url: '/pagesA/coupon/coupon'
		})
	}
	
</script>
<style lang="less" scoped>
	:deep(.uv-drop-down) {
		border-bottom: none !important;
	}
	
	.logout{
		margin: 30rpx;
		padding: 32rpx 0;
		font-size: 30rpx;
		background: #fff;
		text-align: center;
		border-radius: 20rpx;
	}
	
	.store-item{
		margin: 0 30rpx;
		padding: 30rpx 0;
		border-bottom: 1rpx solid #eee;
	}
	
	.content{
		margin: 30rpx;
		background: #fff;
		border-radius: 20rpx;
		padding: 32rpx 26rpx;
	}
	
	.top-count{
		margin-top: 96rpx;
	}
	
	.string{
		font-size: 24rpx;
		margin-top: 26rpx;
	}
	
	.count-item{
		text-align: center;
		// margin-bottom: 78rpx;
		margin: 0 20rpx 78rpx;
	}
	
	// .count-item:nth-child(2n) {
	// 	margin: 0 30rpx 78rpx !important;
	// }
	
	.count-bottom{
		display: flex;
	}
	
	.coupon{
		margin: 0 30rpx;
		padding: 32rpx 26rpx;
		background-color: #fff;
		border-radius: 20rpx;
	}
</style>