<template>
	<view class="send-coupon">
		<uv-alert type="error" description="提示：发放优惠券时，请核对信息后在发放!" fontSize="13"/>
		<view class="coupon-form">
			<formItem label="优惠券名称" layout="left" :colon="false">
				<input type="text" placeholder="优惠券名称" v-model="coupon['couponTitle']" :disabled="true"/>
			</formItem>
			<formItem label="搜索用户" layout="left" :colon="false">
				<input type="text" placeholder="搜索用户" v-model="searchData['phone']" @input="onInputFunc"/>
			</formItem>
			<formItem label="发放用户" layout="top" :colon="false" :border="false">
				<view class="select-user wrap">
					<view class="user flx" v-for="(item, index) in selectUser" :key="index">
						<text style="margin-right: 20rpx;">{{item['phone']}}</text>
						<uv-icon name="close-circle-fill" size="18" @click="delFunc(item.userId, index)"></uv-icon>
					</view>
				</view>
			</formItem>
		</view>
		<view class="search-box">
			<view class="title">搜索结果</view>
			<jueliList ref="jueliListRef" v-model:dataList="userList" :queryFunc="getUserList" :searchData="searchData" 
			:scrollY="true" :init="false" :refreshe="false" :customStyle="{background: '#fff'}" :addField="true"
			height="300px">
				<view class="search-item flx_between" v-for="(item, index) in userList" :key="index" 
				:class="{'active-search': item.check}" @click="selectFunc(item)">
					<text>{{item['phone']}}</text>
					<uv-icon name="checkbox-mark" size="18" color="#E95624" v-if="item.check"></uv-icon>
				</view>
			</jueliList>
		</view>
		
		<view style="margin:100rpx 50rpx;">
			<uv-button shape="circle" text="确定发放" @click="sendFunc" color="#E95624"/>
		</view>
		
		<uv-modal ref="modal" title="发放成功" content='优惠券已发放成功!'></uv-modal>
	</view>
</template>

<script setup>
	import { onLoad } from '@dcloudio/uni-app'
	import { ref, watch } from 'vue';
	import { getUserList, sendCoupon } from '@/http/api.js'
	import toolTip from '../../util/toast';
	
	const coupon = ref({})
	const modal = ref()
	const searchData = ref({
		phone: ''
	})
	const selectUser = ref([])
	const userList = ref([])
	const jueliListRef = ref()
	
	onLoad(op => {
		if(op.id) {
			coupon.value['sysCouponId'] = op.id
			coupon.value['couponTitle'] = decodeURIComponent(op.title)
		}
	})
	
	let timer = null
	function onInputFunc(e) {
		if(timer) clearTimeout(timer)
		
		timer = setTimeout(() => {
			jueliListRef.value.searchFunc()
			console.log(searchData.value['phone'])
		}, 1000)
	}
	
	function selectFunc(item) {
		item.check = !item.check
		
		if(item.check) {
			selectUser.value.push(item)
		}else{
			selectUser.value.forEach((v, i) => {
				if(v.userId == item.userId) {
					selectUser.value.splice(i, 1)
				}
			})
		}
	}
	
	function delFunc(id, index) {
		console.log(id, index)
		userList.value.forEach(v => {
			if(v.userId == id) {
				v.check = !v.check
				selectUser.value.splice(index, 1)
			}
		})
	}
	
	function sendFunc() {
		if(selectUser.value.length == 0) return toolTip.error('未选择发放用户')
		
		let userIds = []
		selectUser.value.forEach(item => {userIds.push(item.userId)})
		
		// console.log(userIds.join(','))
		// return
		sendCoupon({sysCouponId: coupon.value['sysCouponId'], userIds: userIds.join(',')}).then(res => {
			modal.value.open()
		}).catch(() => {})
	}
	
</script>

<style lang="less" scoped>
	.coupon-form{
		background: #fff;
		padding: 0 30rpx;
		margin: 24rpx 0 38rpx;
	}
	
	.user{
		padding: 26rpx;
		background: #F4F4F4;
		font-size: 28rpx;
		margin-right: 24rpx;
		margin-bottom: 24rpx;
		border-radius: 10rpx;
	}
	
	.search-box{
		
		.title{
			margin: 32rpx;
			font-size: 30rpx;
		}
		
		.search-item{
			border-bottom: 1rpx solid #eee;
			margin: 0 36rpx;
			background: #fff;
			padding: 34rpx 0;
		}
		
		.search-item:last-child{
			border-bottom: none;
		}
		
		.active-search{
			color: #E95624;
		}
	}
</style>