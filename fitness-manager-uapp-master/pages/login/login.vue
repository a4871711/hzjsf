<template>
	<view class="login">
		<jueliHeader>登录</jueliHeader>
		<view style="text-align: center;">
			<image src="/static/logo.png" class="logo"></image>
		</view>
		<view class="login-form">
			<view class="login-title">矢力健身管理端</view>
			<view class="form-item">
				<view class="form-label">账号</view>
				<input type="text" class='login-ipt' v-model="formData['username']" placeholder="请输入您的账号"/>
			</view>
			<view class="form-item">
				<view class="form-label">密码</view>
				<view class="flx" style="background: #F6F6F6;border-radius: 42rpx;padding-right: 30rpx;">
					<input :password="password" class='login-ipt' v-model="formData['password']" placeholder="请输入您的密码"/>
					<uv-icon :name="password ? 'eye' : 'eye-fill'" :color="password ? '#606266' : '#E95624'" @click="password = !password"/>
				</view>
			</view>
			<!-- <view class="form-item">
				<view class="form-label">验证码</view>
				<view class="flx" style="text-align: right;">
					<input class="login-ipt" type="text" v-model="formData['captcha']" placeholder="请输入验证码" />
					<image :src="codeImage" class="code" @click="getCode" mode="aspectFill"/>
				</view>
			</view> -->
			<view class="remember flx_between">
				<checkbox-group @change="onChangeFucn($event, 'remember')">
					<view class="flx_center">
						<checkbox style="transform:scale(0.7)" :value="true" color="#E95624"/> 记住密码
					</view>
				</checkbox-group>
				<text class="forget" @click="goForget">忘记密码？</text>
			</view>
			
			<uv-button customStyle="margin-top: 78rpx;" color="#E95624" text="登录" shape="circle" @click="loginFun"/>
		</view>
		
		<view class="agreement">
			<radio-group @change="onChangeFucn($event, 'agreement')">
				<radio style="transform:scale(0.7)" :value="true" color="#E95624"/>
				我已阅读并同意
				<text style="color: #E95624;" @click="toAgreement(5, '用户使用协议')"> 用户使用协议 及 </text> 
				<text style="color: #E95624;" @click="toAgreement(6, '隐私协议')"> 隐私协议 </text>，
				登陆前请阅读
			</radio-group>
		</view>
	</view>
</template>

<script setup>
	import { ref } from 'vue';
	import { onLoad } from '@dcloudio/uni-app'
	import { verifyCode, login, getEnvList } from '@/http/api';
	import formCheck from '@/util/formVerification';
	import toolTip from '@/util/toast';
	import { checkEnv } from '../../util/jueli';

	
	const formData = ref({})
	const popup = ref()
	const codeImage = ref('')
	const checkData = ref({
		remember: false,
		agreement: false
	})
	const password = ref(true)
	const env = [
		'sys:store:list',
		'sys:store:storeStats',
		'sys:sysCoupon:tungouCouponCheck',
		'sys:store:storemember',
		'sys:incomepaydetail:list',
		'sys:privateAppointment:list',
		'sys:privateAppointment:coachBook',
		'sys:managerStats:overview',
		'sys:studentCertification:list',
		'sys:vipTransfer:list',
		'sys:coachComment:list'
	]
	
	onLoad(() => {
		uni.hideHomeButton()
		
		getCode()
		
		if(uni.getStorageSync('account')) {
			Object.assign(formData.value, uni.getStorageSync('account'))
		}
	})
	
	function getCode() {
		codeImage.value = verifyCode(new Date().getTime())
	}
	
	function onChangeFucn(e, key) {
		checkData.value[key] = e.detail.value
	}
	
	function toAgreement(type, title) {
		uni.navigateTo({
			url: `/pagesA/agreement/agreement?type=${type}&title=${title}`
		})
	}
	
	function loginFun() {
		if(!checkData.value.agreement) return toolTip.message('请先勾选用户协议')
		
		let check = formCheck('login', formData.value)
		if(!check) return
		
		login(formData.value).then(res => {
			if(checkData.value.remember && checkData.value.remember.length > 0) {
				uni.setStorageSync('account', {username: formData.value.username, password: formData.value.password})
			}
			
			uni.setStorageSync('token', res.token)
			uni.setStorageSync('user', res)
			
			getEnvList().then(envRes => {
				uni.setStorageSync('envList', Array.isArray(envRes) ? envRes : [])
				
				toolTip.success('登录成功')
				
				if(!checkEnv(env) || !checkEnv(false)) {
					uni.reLaunch({
						url: '/pages/env/env'
					})
				}else{
					uni.reLaunch({
						url: '/pages/index/index'
					})
				}
			}).catch(() => {})
		}).catch(() => {})
	}
	
	function goForget() {
		uni.navigateTo({
			url: '/pages/forget/forget'
		})
	}
</script>

<style>
	page{
		background: #fff !important;
	}
</style>

<style lang="less" scoped>
	.logo{
		width: 368rpx;
		height: 98rpx;
		margin: 160rpx auto 108rpx;
	}
	
	.login-form{
		margin: 0 94rpx;
		border: 1rpx solid transparent;
	}
	
	.login-title{
		font-size: 38rpx;
		font-weight: bold;
		margin-bottom: 46rpx;
	}
	
	.login-ipt{
		flex: 1;
		background: #F6F6F6;
		border-radius: 42rpx;
		padding: 30rpx;
		border: 1px solid #F6F6F6;
		font-size: 24rpx;
		text-align: left;
	}
	
	.form-item{
		margin-bottom: 30rpx;
	}
	
	.form-label{
		font-size: 28rpx;
		font-weight: bold;
		margin-bottom: 15rpx;
	}
	
	.select-ipt{
		width: 100%;
		display: flex;
		align-items: center;
		justify-content: space-between;
		background: #F6F6F6;
		border-radius: 42rpx;
		padding: 30rpx;
		border: 1px solid #F6F6F6;
		font-size: 24rpx;
	}
	
	.code{
		width: 208rpx;
		height: 86rpx;
		border-radius: 20rpx;
		margin-left: 22rpx;
	}
	
	.remember{
		font-size: 24rpx;
		color: #999;
	}
	
	.login-btn{
		margin-top: 78rpx;
	}
	
	.agreement{
		position: fixed;
		bottom: 40rpx;
		left: 0;
		right: 0;
		display: flex;
		flex-direction: row;
		text-align: center;
		align-items: center;
		justify-content: center;
		font-size: 22rpx;
		color: #9B9B9B;
	}
	
	.popup-bar{
		margin: 46rpx 35rpx;
		font-size: 32rpx;
	}
	
	.user-item{
		font-size: 32rpx;
		padding: 32rpx;
		text-align: center;
		background: #fff;
		margin: 30rpx;
		border-radius: 24rpx;
	}
	
	.active-user{
		border: 2px solid #E95624;
		background: #FAECE6;
		color: #E95624;
	}
</style>