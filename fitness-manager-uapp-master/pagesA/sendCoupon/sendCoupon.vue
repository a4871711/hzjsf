<template>
	<view class="send-coupon">
		<uv-alert type="error" description="提示：发放优惠券时，请核对信息后在发放!" fontSize="13"/>
		<view class="coupon-form">
			<formItem label="优惠券名称" layout="left" :colon="false">
				<input type="text" placeholder="优惠券名称" v-model="coupon['couponTitle']" :disabled="true"/>
			</formItem>
			<formItem label="搜索用户" layout="left" :colon="false">
				<input type="text" placeholder="请输入手机号搜索用户" v-model="searchData['phone']" confirm-type="search" @input="onInputFunc" @confirm="triggerSearch"/>
			</formItem>
			<formItem label="发放用户" layout="top" :colon="false" :border="false">
				<view class="select-user wrap">
					<view class="user flx" v-for="(item, index) in selectUser" :key="item.userId || index">
						<text style="margin-right: 20rpx;">{{item['phone']}}</text>
						<uv-icon name="close-circle-fill" size="18" @click="delFunc(item.userId, index)"></uv-icon>
					</view>
				</view>
			</formItem>
		</view>
		<view class="search-box">
			<view class="title">搜索结果</view>
			<jueliList ref="jueliListRef" v-model:dataList="userList" :queryFunc="getUserList" :searchData="searchData" 
			:scrollY="true" :init="false" :customStyle="{background: '#fff'}" fieName="check"
			height="300px" @change="syncCheckedState">
				<view class="search-item flx_between" v-for="(item, index) in userList" :key="item.userId || index" 
				:class="{'active-search': item.check}" @click="selectFunc(item)">
					<text>{{item['phone']}}{{item['nickname'] ? '（' + item['nickname'] + '）' : ''}}</text>
					<uv-icon name="checkbox-mark" size="18" color="#E95624" v-if="item.check"></uv-icon>
				</view>
			</jueliList>
		</view>
		
		<view style="margin:100rpx 50rpx;">
			<uv-button shape="circle" text="确定发放" :disabled="sending" @click="sendFunc" color="#E95624"/>
		</view>
		
		<uv-modal ref="modal" :title="modalTitle" :content="modalContent"></uv-modal>
	</view>
</template>

<script setup>
	import { onLoad } from '@dcloudio/uni-app'
	import { ref } from 'vue';
	import { getUserList, sendCoupon } from '@/http/api.js'
	import toolTip from '../../util/toast';
	
	const coupon = ref({})
	const modal = ref()
	const modalTitle = ref('发放成功')
	const modalContent = ref('优惠券已发放成功!')
	const sending = ref(false)
	const searchData = ref({
		phone: '',
		limit: 20
	})
	const selectUser = ref([])
	const userList = ref([])
	const jueliListRef = ref()
	
	onLoad(op => {
		if(op.id) {
			coupon.value['sysCouponId'] = op.id
			try {
				coupon.value['couponTitle'] = decodeURIComponent(op.title || '')
			} catch (e) {
				coupon.value['couponTitle'] = op.title || ''
			}
		}
	})
	
	let timer = null
	function triggerSearch() {
		if(timer) {
			clearTimeout(timer)
			timer = null
		}
		searchData.value.phone = (searchData.value.phone || '').trim()
		if(!searchData.value.phone) {
			userList.value = []
			return
		}
		jueliListRef.value && jueliListRef.value.search()
	}

	function onInputFunc() {
		if(timer) clearTimeout(timer)
		
		timer = setTimeout(() => {
			triggerSearch()
		}, 500)
	}

	function syncCheckedState() {
		userList.value.forEach(item => {
			item.check = selectUser.value.some(v => String(v.userId) === String(item.userId))
		})
	}
	
	function selectFunc(item) {
		const existIdx = selectUser.value.findIndex(v => String(v.userId) === String(item.userId))
		if(existIdx === -1) {
			item.check = true
			selectUser.value.push({
				userId: item.userId,
				phone: item.phone,
				nickname: item.nickname
			})
		}else{
			item.check = false
			selectUser.value.splice(existIdx, 1)
		}
	}
	
	function delFunc(id, index) {
		const existIdx = selectUser.value.findIndex(v => String(v.userId) === String(id))
		if(existIdx !== -1) {
			selectUser.value.splice(existIdx, 1)
		}else if(index >= 0 && index < selectUser.value.length) {
			selectUser.value.splice(index, 1)
		}
		userList.value.forEach(v => {
			if(String(v.userId) === String(id)) {
				v.check = false
			}
		})
	}
	
	function sendFunc() {
		if(sending.value) return
		if(!coupon.value['sysCouponId']) return toolTip.error('优惠券信息缺失')
		if(selectUser.value.length == 0) return toolTip.error('未选择发放用户')
		
		const userIds = selectUser.value.map(item => item.userId)
		sending.value = true
		sendCoupon({sysCouponId: coupon.value['sysCouponId'], userIds: userIds.join(',')}).then(res => {
			const failCount = res && res.failCount ? Number(res.failCount) : 0
			modalTitle.value = failCount > 0 ? '发放完成' : '发放成功'
			modalContent.value = (res && res.msg) ? res.msg : '优惠券已发放成功!'
			selectUser.value = []
			userList.value.forEach(v => { v.check = false })
			modal.value.open()
		}).catch(() => {}).finally(() => {
			sending.value = false
		})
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