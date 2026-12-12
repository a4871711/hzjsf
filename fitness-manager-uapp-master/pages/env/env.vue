<template>
	<view>
		<view>
			<image :src="logoImage" class="logo"></image>
		</view>
		<view style="margin-left: 100rpx;text-align: left;">
			<view class="">矢力健身管理端，</view>
			<view class="">需要查看更多权限信息请联系客服</view>
		</view>
	</view>
	
	<view class="logout" @click="logout">退出登录</view>
</template>

<script setup>
	import logoImage from '../../src-assets/logo.png'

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
</script>

<style>
	page{
		background: #fff;
		text-align: center;
		font-size: 30rpx;
		font-weight: bold;
	}
</style>

<style lang="less" scoped>
	
	
	.logo{
		width: 368rpx;
		height: 98rpx;
		margin: 160rpx auto 108rpx;
	}
	
	.logout{
		position: fixed;
		bottom: 88rpx;
		left: 30rpx;
		right: 30rpx;
		padding: 32rpx 0;
		font-size: 30rpx;
		background: #f4f4f4;
		text-align: center;
		border-radius: 20rpx;
	}
</style>
