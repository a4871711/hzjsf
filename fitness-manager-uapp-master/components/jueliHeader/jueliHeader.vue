<template>
	<view>
		<!-- #ifdef MP-WEIXIN -->
			<view :style="{
				height: `${(statusBarHeight + height + (top - statusBarHeight) + 6) * 2}rpx`
			}" />
			<view class="header" :style="{background: props.background}">
				<view class="header-status-bar" :style="{height: `${statusBarHeight * 2}rpx`}"/>
				<view class="header-content" :style="{
					height: `${height * 2}rpx`,
					marginTop: `${(top - statusBarHeight) * 2}rpx`,
					marginRight: `${(windowWidth - right) * 2}rpx`,
					marginLeft: '30rpx',
					paddingBottom: '12rpx'
				}">
					<view class="header-left flx">
						<slot name="left"></slot>
					</view>
					<view class="header-center">
						<slot></slot>
					</view>
					<view class="header-right flx">
						<slot name="right"></slot>
					</view>
				</view>
			</view>
		<!-- #endif -->
		
		<!-- #ifdef APP -->
			<view class="header">
				<view class="header-status-bar"></view>
				<view class="temp" />
				<slot></slot>
			</view>
		<!-- #endif -->
	</view>
</template>

<script setup>
	const props = defineProps({
		background: {type: String, default: '#fff'}
	})
	
	const { bottom, height, top, width, left, right } = uni.getMenuButtonBoundingClientRect()
	const { statusBarHeight, windowWidth } = uni.getSystemInfoSync()
</script>

<style lang="less" scoped>
	.header{
		position: fixed;
		top: 0;
		right: 0;
		left: 0;
		z-index: 99999;
		overflow: hidden;
		background: #fff;
		font-size: 28rpx;
		/* #ifdef APP */
			padding: 0 30rpx;
		/* #endif */
	}
	
	.header-content{
		display: flex;
		justify-content: space-between;
		align-items: center;
	}
	
	.header-status-bar{
		/* #ifdef APP */
			height: var(--status-bar-height);
		/* #endif */
	}
	
	.temp{
		height: var(--status-bar-height);
	}
</style>