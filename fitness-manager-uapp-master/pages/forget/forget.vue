<template>
	<view class="forget">
		<view class="login-form">
			<view class="forget-title">忘记密码</view>
			<view class="forget-tip" style="margin-bottom: 64rpx;">请仔细填写以下信息，以免后期登陆异常</view>
			<view class="form-item">
				<view class="form-label">手机号码</view>
				<input type="text" class='login-ipt' v-model="formData['phone']" placeholder="请输入您的手机号码"/>
			</view>
			<view class="form-item">
				<view class="form-label">验证密码</view>
				<view class="select-ipt">
					<input type="text" v-model="formData['code']" placeholder="请输入验证码"/>
					<view class="code" style="color: #E95624;">
						<text v-if="countdown > 0">{{countdown}}秒后重试</text>
						<text v-else @click="getVerificationCode">获取验证码</text>
					</view>
				</view>
			</view>
			<view class="form-item">
				<view class="form-label">密码</view>
				<input type="text" v-model="formData['password']" class='login-ipt' placeholder="请输入您的密码"/>
			</view>
			<view class="form-item">
				<view class="form-label">确认密码</view>
				<input type="text" v-model="formData['confirmPassword']" class='login-ipt' placeholder="请输入您的密码"/>
			</view>
			<view class="forget-tip">密码长度8-16位，必须同时含有字母和数字</view>
			<uv-button customStyle="margin-top: 78rpx;" color="#E95624" text="确定" shape="circle" @click="modifyFunc"/>
		</view>
	</view>
</template>

<script setup>
	import { ref } from 'vue';
	import { sendCode, modifyPassword } from '@/http/api.js'
	import toolTip from '../../util/toast';
	import formCheck from '../../util/formVerification';

	const countdown = ref(0)
	const formData = ref({})
	
	function startCountdown() {
		countdown.value = 60
		const intervalId = setInterval(() => {
			if(countdown.value <= 0) {
				clearInterval(intervalId)
			}
			
			countdown.value--
		}, 1000);
	}
	
	function getVerificationCode() {
		if(!formData.value['phone']) return toolTip.error('请先填写手机号')
		
		sendCode(formData.value['phone']).then(res => {
			startCountdown()
		}).catch(() => {})
	}
	
	function modifyFunc() {
		let check = formCheck('forget', formData.value)
		if(!check) return
		
		if(formData.value['password'] != formData.value['confirmPassword']) return toolTip.error('密码与确认密码不一致')
		
		let result = JSON.parse(JSON.stringify(formData.value))
		delete result['confirmPassword']
		
		modifyPassword(result).then(res => {
			toolTip.success('修改成功')
			uni.navigateTo({
				url: '/pages/login/login'
			})
		}).catch(() => {})
	}
</script>


<style>
	page{
		background: #fff;
	}
</style>
<style lang="less" scoped>
	
	.login-form{
		margin: 0 94rpx;
		border: 1rpx solid transparent;
	}
	
	.forget-title{
		font-size: 38rpx;
		font-weight: bold;
		margin-bottom: 28rpx;
		margin-top: 105rpx;
	}
	
	.forget-tip{
		font-size: 26rpx;
		color: #666;
	}
	
	.login-ipt{
		width: 100%;
		background: #F6F6F6;
		border-radius: 42rpx;
		padding: 30rpx;
		border: 1px solid #F6F6F6;
		font-size: 24rpx;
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
</style>