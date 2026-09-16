<template>
	<view class="workbench-page">
		<view class="coach-header" v-if="coach">
			<image class="avatar" :src="coach.avatarUrl || '/static/image/my_img.png'" mode="aspectFill" />
			<view class="coach-main">
				<view class="coach-title">
					<text class="coach-name">{{ coach.coachName || '教练' }}</text>
					<text class="coach-level" v-if="coach.coachLevel">{{ coach.coachLevel }}</text>
				</view>
				<view class="coach-meta">{{ coach.storeNames || '暂未配置服务门店' }}<text v-if="coach.coachNo"> · 工号 {{ coach.coachNo }}</text></view>
			</view>
			<view class="identity-switch" @click="switchToMember">⇄ 切换</view>
		</view>

		<view class="summary-card" v-if="isCoach">
			<view class="summary-item">
				<text class="summary-value">{{ stats.monthFinishedLessons }}</text>
				<text class="summary-label">本月已上课时</text>
			</view>
			<view class="summary-divider"></view>
			<view class="summary-item">
				<text class="summary-value">{{ stats.pendingLessons }}</text>
				<text class="summary-label">待上课时</text>
			</view>
			<view class="summary-divider"></view>
			<view class="summary-item">
				<text class="summary-value fee">¥{{ formatMoney(stats.expectedLessonFee) }}</text>
				<text class="summary-label">预计课时费</text>
			</view>
		</view>

        <view class="pending-section" v-if="isCoach && pendingAppointments.length">
            <view class="section-head">待确认预约 · {{ pendingAppointments.length }}</view>
            <view class="pending-card" v-for="item in pendingAppointments" :key="item.id">
                <view class="pending-title">{{ item.memberName || '会员' }} · {{ item.productName || '私教课程' }}</view>
                <view class="pending-meta">{{ item.appointmentDate }} {{ item.startTime }}—{{ item.endTime }}</view>
                <view class="pending-meta">{{ item.storeName || '--' }}</view>
                <view class="reschedule-link" v-if="canReschedule(item)" @click="openReschedule(item)">改签时间</view>
                <view class="pending-action" @click="confirmAppointment(item)">{{ confirmingId === item.id ? '确认中…' : '确认预约' }}</view>
            </view>
            <view class="pending-tip">请在开课前确认；未确认将自动取消，已确认后由会员扫码签课，未扫码需后台人工签课。</view>
        </view>

		<view class="course-section" v-if="isCoach">
			<view class="section-head">
				<text>今日课程 · {{ todayLabel }}</text>
			</view>
			<view class="course-card" v-for="item in todayAppointments" :key="item.appointmentNo"
				@click="openAppointmentDetail(item)" hover-class="course-card-active">
				<view class="course-time">
					<text class="start-time">{{ item.startTime || '--:--' }}</text>
					<text class="end-time">{{ item.endTime || '--:--' }}</text>
				</view>
				<view class="course-line"></view>
				<view class="course-main">
					<view class="course-name">
						{{ item.productName || '私教课程' }}
						<text v-if="item.packageLessonCount"> · {{ item.packageLessonCount }} 节课包</text>
					</view>
					<view class="member-line">
						<text class="private-tag">私教</text>
						<text>{{ item.memberName || '未命名会员' }}</text>
						<text v-if="item.memberMobile"> · {{ maskMobile(item.memberMobile) }}</text>
					</view>
					<view class="store-line" v-if="item.storeName">{{ item.storeName }}</view>
					<view class="reschedule-link" v-if="canReschedule(item)" @click.stop="openReschedule(item)">改签时间</view>
				</view>
				<text class="status" :class="item.statusClassName">{{ item.statusLabel }}</text>
			</view>
			<view class="empty" v-if="loaded && !todayAppointments.length">今天暂无私教课程</view>
		</view>

		<view class="empty identity-empty" v-if="loaded && !isCoach">
			<text>当前账号未绑定正常状态的私教</text>
			<text class="empty-tip">请联系管理员在后台“教练管理”中绑定会员账号</text>
		</view>

		<coach-tabbar v-if="isCoach" active="home" :coach-type="coach && coach.coachType" />
		<view class="reschedule-mask" v-if="rescheduleVisible" @click="closeReschedule">
			<view class="reschedule-dialog" @click.stop>
				<view class="reschedule-title">改签上课时间</view>
				<view class="reschedule-description">{{ rescheduleForm.memberName }} · {{ rescheduleForm.productName }}</view>
				<view class="reschedule-description">原时段：{{ rescheduleForm.originalDate }} {{ rescheduleForm.originalStart }}—{{ rescheduleForm.originalEnd }}</view>
				<picker mode="date" :value="rescheduleForm.date" :start="todayDate" :disabled="rescheduling" @change="onRescheduleDate">
					<view class="reschedule-field"><text>上课日期</text><text>{{ rescheduleForm.date || '请选择' }} ›</text></view>
				</picker>
				<picker mode="time" :value="rescheduleForm.startTime" :disabled="rescheduling" @change="onRescheduleTime">
					<view class="reschedule-field"><text>开始时间</text><text>{{ rescheduleForm.startTime || '请选择' }} ›</text></view>
				</picker>
				<view class="reschedule-description">保留原课程时长、教练和门店，结束时间按原时长顺延。</view>
				<view class="reschedule-actions"><view @click="closeReschedule">取消</view><view class="submit" @click="submitReschedule">{{ rescheduling ? '提交中…' : '确认改签' }}</view></view>
			</view>
		</view>

	</view>
</template>

<script>
	import CoachTabbar from '@/components/coach-tabbar/coach-tabbar.vue'
	import { getPrivateCoachWorkbench, confirmPrivateAppointment, reschedulePrivateAppointmentByCoach } from '@/api/private-training.js'

	export default {
		components: { CoachTabbar },
		data() {
			return {
				loaded: false,
				loading: false,
				isCoach: false,
				coach: null,
				stats: {
					monthFinishedLessons: 0,
					pendingLessons: 0,
					expectedLessonFee: 0
				},
				todayAppointments: [],
                pendingAppointments: [],
                confirmingId: null,
                rescheduleVisible: false,
                rescheduling: false,
                rescheduleForm: {}
			}
		},
		computed: {
			todayDate() {
				const now = new Date();
				const pad = value => value < 10 ? '0' + value : String(value);
				return now.getFullYear() + '-' + pad(now.getMonth() + 1) + '-' + pad(now.getDate());
			},
			todayLabel() {
				const now = new Date();
				return `${now.getMonth() + 1}/${now.getDate()}`;
			}
		},
		onShow() {
			this.loadWorkbench();
		},
		onPullDownRefresh() {
			this.loadWorkbench(() => uni.stopPullDownRefresh());
		},
		methods: {
			canReschedule(item) {
				if (!item || !item.id || [1, 5].indexOf(Number(item.appointmentStatus)) < 0) return false;
				const date = new Date(String(item.appointmentDate || '').replace(/-/g, '/') + ' ' + String(item.startTime || '').slice(0, 5) + ':00');
				return !isNaN(date.getTime()) && date.getTime() > Date.now();
			},
			openReschedule(item) {
				if (!this.canReschedule(item) || this.rescheduling) return;
				this.rescheduleForm = {
					appointmentId: item.id, memberName: item.memberName || '会员', productName: item.productName || '私教课程',
					date: item.appointmentDate, startTime: String(item.startTime).slice(0, 5),
					originalDate: item.appointmentDate, originalStart: item.startTime, originalEnd: item.endTime
				};
				this.rescheduleVisible = true;
			},
			closeReschedule() {
				if (!this.rescheduling) this.rescheduleVisible = false;
			},
			onRescheduleDate(event) { this.rescheduleForm.date = event.detail.value; },
			onRescheduleTime(event) { this.rescheduleForm.startTime = event.detail.value; },
			async submitReschedule() {
				if (this.rescheduling) return;
				const f = this.rescheduleForm;
				const start = new Date(String(f.date || '').replace(/-/g, '/') + ' ' + f.startTime + ':00');
				if (!/^\d{4}-\d{2}-\d{2}$/.test(f.date || '') || !/^\d{2}:\d{2}$/.test(f.startTime || '') || isNaN(start.getTime()) || start.getTime() <= Date.now()) {
					this.config.Toast('请选择未来的上课日期和时间');
					return;
				}
				this.rescheduling = true;
				try {
					await reschedulePrivateAppointmentByCoach({ appointmentId: f.appointmentId, date: f.date, startTime: f.startTime });
					this.config.Toast('改签成功');
					this.rescheduleVisible = false;
					this.loadWorkbench();
				} catch (e) {
					this.config.Toast((e && e.message) || '改签失败，请核对时段后重试');
				} finally { this.rescheduling = false; }
			},
			openAppointmentDetail(item) {
				const detail = {
					appointmentNo: item.appointmentNo || '',
					productName: item.productName || '私教课程',
					packageLessonCount: item.packageLessonCount || '',
					lessonCount: item.lessonCount || 1,
					memberId: item.memberId || '',
					memberName: item.memberName || '未命名会员',
					memberMobile: item.memberMobile || '',
					storeName: item.storeName || '',
					appointmentDate: item.appointmentDate || '',
					startTime: item.startTime || '',
					endTime: item.endTime || '',
					appointmentStatus: item.appointmentStatus,
					cancelReason: item.cancelReason || ''
				};
				uni.navigateTo({
					url: '/pagesA/private_coach_appointment_detail/private_coach_appointment_detail?detail=' +
						encodeURIComponent(JSON.stringify(detail))
				});
			},
			switchToMember() {
				const pages = getCurrentPages();
				if (pages.length > 1) {
					uni.navigateBack();
					return;
				}
				uni.switchTab({ url: '/pages/my/my' });
			},
			loadWorkbench(done) {
				if (this.loading) {
					done && done();
					return;
				}
				this.loading = true;
				getPrivateCoachWorkbench().then((res) => {
					const data = res.data || {};
					this.isCoach = !!data.isCoach;
					this.coach = data.coach || null;
                    this.pendingAppointments = data.pendingAppointments || [];
					this.stats = Object.assign({
						monthFinishedLessons: 0,
						pendingLessons: 0,
						expectedLessonFee: 0
					}, data.stats || {});
					this.todayAppointments = (data.todayAppointments || []).map(item => Object.assign({}, item, {
						statusLabel: this.statusText(item.appointmentStatus),
						statusClassName: this.statusClass(item.appointmentStatus)
					}));
				}).catch((e) => {
					this.isCoach = false;
					this.coach = null;
					this.todayAppointments = [];
                    this.pendingAppointments = [];
					this.config.Toast((e && e.message) || '教练首页加载失败');
				}).then(() => {
					this.loaded = true;
					this.loading = false;
					done && done();
				});
			},
            confirmAppointment(item) {
                if (this.confirmingId) return;
                uni.showModal({
                    title: '确认预约',
                    content: '确认能按时授课？确认后请会员到店扫描门店上课码完成签课。',
                    success: async (res) => {
                        if (!res.confirm || this.confirmingId) return;
                        this.confirmingId = item.id;
                        try {
                            await confirmPrivateAppointment({ appointmentId: item.id });
                            this.config.Toast('预约已确认');
                            this.loadWorkbench();
                        } catch (e) {
                            this.config.Toast((e && e.message) || '确认失败');
                            this.loadWorkbench();
                        } finally { this.confirmingId = null; }
                    }
                });
            },
			statusText(status) {
				return ({ 5: '待确认', 1: '已预约', 2: '已取消', 3: '已签课', 4: '爽约' })[Number(status)] || '未知';
			},
			statusClass(status) {
				if (Number(status) === 1 || Number(status) === 5) return 'is-booked';
				if (Number(status) === 3) return 'is-done';
				if (Number(status) === 4) return 'is-warning';
				return 'is-gray';
			},
			formatMoney(value) {
				const amount = Number(value || 0);
				if (!Number.isFinite(amount)) return '0';
				return Number.isInteger(amount) ? String(amount) : amount.toFixed(2);
			},
			maskMobile(value) {
				const mobile = String(value || '');
				if (mobile.length < 7) return mobile;
				return `${mobile.slice(0, 3)}****${mobile.slice(-4)}`;
			}
		}
	}
</script>

<style lang="scss" scoped>
    .reschedule-link { display: inline-block; padding: 12rpx 0 0; color: #FF5617; font-size: 23rpx; }
    .reschedule-mask { position: fixed; z-index: 1001; inset: 0; display: flex; align-items: center; justify-content: center; padding: 30rpx; background: rgba(0,0,0,.4); }
    .reschedule-dialog { width: 100%; box-sizing: border-box; padding: 30rpx; border-radius: 22rpx; background: #FFF; }
    .reschedule-title { font-size: 32rpx; font-weight: bold; color: #24252A; margin-bottom: 16rpx; }
    .reschedule-description { margin: 12rpx 0; font-size: 22rpx; line-height: 1.7; color: #96979D; }
    .reschedule-field { display: flex; justify-content: space-between; padding: 26rpx 0; border-bottom: 1rpx solid #EEE; font-size: 26rpx; }
    .reschedule-actions { display: flex; margin-top: 24rpx; }
    .reschedule-actions view { flex: 1; padding: 20rpx; text-align: center; border-radius: 40rpx; font-size: 26rpx; }
    .reschedule-actions .submit { color: #FFF; background: #FF5617; }
    .pending-section { margin: 30rpx 28rpx; }
    .pending-card { padding: 24rpx; margin-bottom: 16rpx; border-radius: 20rpx; background: #fff; }
    .pending-title { font-weight: bold; font-size: 28rpx; color: #222; }
    .pending-meta, .pending-tip { font-size: 23rpx; color: #888; margin-top: 12rpx; line-height: 1.6; }
    .pending-action { margin: 18rpx 0 0 auto; padding: 14rpx; width: 170rpx; text-align: center; background: #ff571a; color: #fff; border-radius: 30rpx; font-size: 24rpx; }
	page { background: #F4F4F4; }
	.workbench-page { min-height: 100vh; padding-bottom: calc(120rpx + constant(safe-area-inset-bottom)); padding-bottom: calc(120rpx + env(safe-area-inset-bottom)); background: #F4F4F6; box-sizing: border-box; }
	.coach-header { position: relative; display: flex; align-items: center; min-height: 155rpx; padding: 34rpx 34rpx 64rpx; color: #FFF; background: linear-gradient(120deg, #FF5617, #FF803D); }
	.avatar { width: 104rpx; height: 104rpx; flex: 0 0 auto; border: 4rpx solid rgba(255, 255, 255, .42); border-radius: 50%; }
	.coach-main { min-width: 0; margin-left: 22rpx; padding-right: 140rpx; }
	.coach-title { display: flex; align-items: center; min-width: 0; }
	.coach-name { overflow: hidden; max-width: 220rpx; font-size: 36rpx; font-weight: 900; text-overflow: ellipsis; white-space: nowrap; }
	.coach-level { margin-left: 14rpx; padding: 7rpx 13rpx; color: #FFF; background: rgba(255, 255, 255, .22); border-radius: 22rpx; font-size: 20rpx; }
	.coach-meta { overflow: hidden; margin-top: 12rpx; color: rgba(255, 255, 255, .88); font-size: 22rpx; text-overflow: ellipsis; white-space: nowrap; }
	.identity-switch { position: absolute; top: 55rpx; right: 28rpx; padding: 15rpx 20rpx; color: #FFF; background: rgba(255, 255, 255, .20); border: 1rpx solid rgba(255, 255, 255, .28); border-radius: 32rpx; font-size: 22rpx; font-weight: 800; }
	.summary-card { position: relative; z-index: 2; display: flex; align-items: center; margin: -36rpx 28rpx 0; padding: 34rpx 6rpx; background: #FFF; border-radius: 22rpx; box-shadow: 0 12rpx 30rpx rgba(24, 27, 35, .07); }
	.summary-item { display: flex; flex: 1; flex-direction: column; align-items: center; min-width: 0; }
	.summary-value { color: #1C1D21; font-size: 41rpx; font-weight: 900; line-height: 52rpx; }
	.summary-value.fee { color: #FF5617; font-size: 36rpx; }
	.summary-label { margin-top: 8rpx; color: #9A9BA4; font-size: 22rpx; white-space: nowrap; }
	.summary-divider { width: 1rpx; height: 62rpx; background: #EEEFF2; }
	.course-section { margin: 36rpx 28rpx 0; }
	.section-head { padding-bottom: 22rpx; color: #1C1D21; font-size: 32rpx; font-weight: 900; }
	.course-card { display: flex; align-items: center; min-height: 128rpx; margin-bottom: 18rpx; padding: 20rpx 24rpx; background: #FFF; border-radius: 22rpx; box-sizing: border-box; }
	.course-card-active { opacity: .78; }
	.course-time { display: flex; width: 92rpx; flex: 0 0 auto; flex-direction: column; align-items: center; }
	.start-time { color: #1C1D21; font-size: 30rpx; font-weight: 900; }
	.end-time { margin-top: 6rpx; color: #A8A9B1; font-size: 22rpx; }
	.course-line { width: 7rpx; height: 76rpx; margin: 0 22rpx 0 8rpx; flex: 0 0 auto; background: #FF5617; border-radius: 8rpx; }
	.course-main { min-width: 0; flex: 1; }
	.course-name { overflow: hidden; color: #222328; font-size: 27rpx; font-weight: 900; text-overflow: ellipsis; white-space: nowrap; }
	.member-line { display: flex; align-items: center; overflow: hidden; margin-top: 11rpx; color: #85868E; font-size: 22rpx; white-space: nowrap; }
	.private-tag { margin-right: 10rpx; padding: 4rpx 9rpx; color: #FF5617; background: #FFF0E8; border-radius: 9rpx; font-size: 19rpx; }
	.store-line { overflow: hidden; margin-top: 8rpx; color: #A8A9B1; font-size: 20rpx; text-overflow: ellipsis; white-space: nowrap; }
	.status { margin-left: 16rpx; padding: 9rpx 14rpx; flex: 0 0 auto; color: #909399; background: #F4F4F5; border-radius: 18rpx; font-size: 20rpx; }
	.status.is-booked { color: #E15B00; background: #FFF0E6; }
	.status.is-done { color: #159658; background: #E9F8F0; }
	.status.is-warning { color: #C77B00; background: #FFF5DD; }
	.empty { padding: 70rpx 20rpx; color: #999; text-align: center; font-size: 25rpx; }
	.identity-empty { display: flex; flex-direction: column; margin: 24rpx; background: #FFF; border-radius: 20rpx; }
	.empty-tip { margin-top: 16rpx; color: #BBB; font-size: 21rpx; line-height: 34rpx; }
</style>
