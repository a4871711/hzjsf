<template>
	<view class="detail-page" v-if="loaded">
		<view class="status-card">
			<view class="status" :class="appointment.statusClassName">
				{{ appointment.statusLabel }}
			</view>
			<view class="course-name">{{ appointment.productName || '私教课程' }}</view>
			<view class="course-meta" v-if="appointment.packageLessonCount">
				{{ appointment.packageLessonCount }} 节课包 · 本次 {{ appointment.lessonCount || 1 }} 节
			</view>
		</view>

		<view class="card" v-if="appointment.id" @click="openTrainingPlan">
            <view class="section-title">训练计划 ›</view>
            <view class="row">查看或填写本次预约的训练计划</view>
        </view>
		<view class="card">
			<view class="section-title">预约信息</view>
			<view class="datetime">
				<text>{{ appointment.appointmentDate || '--' }}</text>
				<text>{{ appointment.startTime || '--:--' }} - {{ appointment.endTime || '--:--' }}</text>
			</view>
			<view class="row"><text>上课门店</text><text>{{ appointment.storeName || '--' }}</text></view>
			<view class="row"><text>预约编号</text><text>{{ appointment.appointmentNo || '--' }}</text></view>
			<view class="row" v-if="appointment.cancelReason"><text>取消原因</text><text>{{ appointment.cancelReason }}</text></view>
		</view>

		<view class="card">
			<view class="section-title">预约会员</view>
			<view class="row"><text>会员姓名</text><text>{{ appointment.memberName || '未命名会员' }}</text></view>
			<view class="row"><text>手机号码</text><text>{{ appointment.maskedMobile || '--' }}</text></view>
			<view class="member-courses" v-if="appointment.memberId" @click="goMemberCourses">查看该会员的课程 ›</view>
		</view>
	</view>
</template>

<script>
	export default {
		data() {
			return {
				appointment: {},
				loaded: false
			}
		},
		onLoad(options) {
			try {
				// 路由可能重复编码参数；限定解码次数，兼容原生跳转和路由跳转。
				const raw = options && options.detail;
				let parsed = raw;
				for (let attempt = 0; typeof parsed === 'string' && attempt < 4; attempt++) {
					try {
						parsed = JSON.parse(parsed);
						break;
					} catch (err) {
						if (attempt === 3) throw err;
						const decoded = decodeURIComponent(parsed);
						if (decoded === parsed) throw err;
						parsed = decoded;
					}
				}
				if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
					throw new Error('预约详情必须为对象');
				}
				const appointment = { ...parsed };
				appointment.statusLabel = this.statusText(appointment.appointmentStatus);
				appointment.statusClassName = this.statusClass(appointment.appointmentStatus);
				appointment.maskedMobile = this.maskMobile(appointment.memberMobile);
				this.appointment = appointment;
			} catch (e) {
				console.error('预约详情参数解析失败');
				this.appointment = {};
				uni.showToast({ title: '预约详情参数不正确', icon: 'none' });
			}
			this.loaded = true;
		},
		methods: {
            openTrainingPlan() {
                uni.navigateTo({ url: '/pagesA/private_training_plan/private_training_plan?appointmentId=' + this.appointment.id });
            },
			statusText(status) {
				return ({ 5: '待确认', 1: '已预约', 2: '已取消', 3: '已签课', 4: '已爽约' })[Number(status)] || '未知状态';
			},
			statusClass(status) {
				if (Number(status) === 1 || Number(status) === 5) return 'is-booked';
				if (Number(status) === 3) return 'is-done';
				if (Number(status) === 4) return 'is-warning';
				return 'is-gray';
			},
			maskMobile(value) {
				const mobile = String(value || '');
				if (mobile.length < 7) return mobile;
				return mobile.slice(0, 3) + '****' + mobile.slice(-4);
			},
			goMemberCourses() {
				uni.navigateTo({
					url: '/pagesA/private_coach_member_courses/private_coach_member_courses?memberId=' + this.appointment.memberId
				});
			}
		}
	}
</script>

<style lang="scss" scoped>
	page { background: #F4F4F6; }
	.detail-page { min-height: 100vh; padding: 24rpx; background: #F4F4F6; box-sizing: border-box; }
	.status-card { padding: 34rpx 30rpx; color: #FFF; background: linear-gradient(120deg, #FF5617, #FF803D); border-radius: 22rpx; }
	.status { display: inline-flex; padding: 7rpx 16rpx; color: #E15B00; background: #FFF0E6; border-radius: 18rpx; font-size: 21rpx; font-weight: 700; }
	.status.is-done { color: #159658; background: #E9F8F0; }
	.status.is-warning { color: #C77B00; background: #FFF5DD; }
	.status.is-gray { color: #777; background: #F0F0F0; }
	.course-name { margin-top: 22rpx; font-size: 36rpx; font-weight: 900; }
	.course-meta { margin-top: 12rpx; color: rgba(255, 255, 255, .82); font-size: 23rpx; }
	.card { margin-top: 22rpx; padding: 28rpx; background: #FFF; border-radius: 20rpx; }
	.section-title { margin-bottom: 17rpx; color: #24252A; font-size: 29rpx; font-weight: 900; }
	.datetime { display: flex; margin-bottom: 14rpx; padding: 20rpx; justify-content: space-between; color: #E15B00; background: #FFF5EF; border-radius: 14rpx; font-size: 27rpx; font-weight: 800; }
	.row { display: flex; min-height: 62rpx; align-items: center; color: #999; font-size: 23rpx; }
	.row text:last-child { flex: 1; margin-left: 28rpx; color: #444; text-align: right; word-break: break-all; }
	.member-courses { margin-top: 18rpx; padding-top: 22rpx; color: #E15B00; border-top: 1rpx solid #EEE; text-align: right; font-size: 24rpx; }
</style>
