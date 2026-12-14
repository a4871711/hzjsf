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
		<view class="sign-entry" v-if="isCoach" @click="openSignCode">门店上课码 · 会员扫码签课 ›</view>

        <view class="pending-section" v-if="isCoach && pendingAppointments.length">
            <view class="section-head">待确认预约 · {{ pendingAppointments.length }}</view>
            <view class="pending-card" v-for="item in pendingAppointments" :key="item.id">
                <view class="pending-title">{{ item.memberName || '会员' }} · {{ item.productName || '私教课程' }}</view>
                <view class="pending-meta">{{ item.appointmentDate }} {{ item.startTime }}—{{ item.endTime }}</view>
                <view class="pending-meta">{{ item.storeName || '--' }}</view>
                <view class="training-link" v-if="item.trainingPlanVersion || [1, 3, 5].indexOf(Number(item.appointmentStatus)) >= 0" @click.stop="openTrainingPlan(item)">
                        <text :class="{ prepared: !!item.trainingPlanVersion }">{{ item.trainingPlanVersion ? '已备课' : '未备课' }}</text>
                        <text>{{ item.trainingPlanVersion ? '查看训练计划 ›' : '去备课 ›' }}</text>
                    </view>
					<view class="reschedule-link" v-if="canReschedule(item)" @click="openReschedule(item)">改签时间</view>
                <view class="cancel-link" v-if="canCancel(item)" @click="cancelAppointment(item)">取消预约</view>
                <view class="pending-action" @click="confirmAppointment(item)">{{ confirmingId === item.id ? '确认中…' : '确认预约' }}</view>
            </view>
            <view class="pending-tip">请在开课前确认；未确认将自动取消，已确认后由会员扫码签课，未扫码需后台人工签课。</view>
        </view>

		<view class="course-section" v-if="isCoach">
			<view class="section-head course-head-row">
				<text>课程 · 共 {{ courseList.length }} 节</text>
				<text class="reset-filter" v-if="isFiltered" @click="resetCourseFilter">重置今天</text>
			</view>
			<view class="course-filter-card">
				<view class="date-range-row">
					<picker class="date-chip-picker" mode="date" :value="startDate" @change="changeStartDate">
						<view class="date-chip">
							<text class="date-chip-label">开始</text>
							<text class="date-chip-val">{{ startDate }}</text>
						</view>
					</picker>
					<text class="date-sep">至</text>
					<picker class="date-chip-picker" mode="date" :value="endDate" @change="changeEndDate">
						<view class="date-chip">
							<text class="date-chip-label">结束</text>
							<text class="date-chip-val">{{ endDate }}</text>
						</view>
					</picker>
				</view>
				<view class="phone-search-row">
					<input
						class="phone-search-input"
						type="number"
						maxlength="20"
						v-model.trim="memberPhone"
						placeholder="请输入会员手机号码搜索"
						confirm-type="search"
						@confirm="searchCourses" />
					<text class="phone-clear" v-if="memberPhone" @click="clearMemberPhone">清空</text>
					<view class="phone-search-btn" @click="searchCourses">搜索</view>
				</view>
			</view>
			<view class="course-card" v-for="item in courseList" :key="item.appointmentNo"
				@click="openAppointmentDetail(item)" hover-class="course-card-active">
				<view class="course-time">
					<text class="course-date-tag" v-if="showCardDate">{{ shortDate(item.appointmentDate) }}</text>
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
					<view class="cancel-link" v-if="canCancel(item)" @click.stop="cancelAppointment(item)">取消预约</view>
				</view>
				<text class="status" :class="item.statusClassName">{{ item.statusLabel }}</text>
			</view>
			<view class="empty" v-if="loaded && !courseList.length">所选条件下暂无私教课程</view>
		</view>

		<view class="empty identity-empty" v-if="loaded && !isCoach">
			<text>当前账号未绑定正常状态的教练</text>
			<text class="empty-tip">请联系管理员在后台“教练管理”中绑定会员账号</text>
		</view>

		<coach-tabbar v-if="isCoach" active="home" :coach-type="coach && coach.coachType" />
		<view class="sign-mask" v-if="signVisible" @click="closeSignCode">
			<view class="sign-panel" @click.stop>
				<view class="sign-title">门店上课码</view>
				<picker :range="signStores" range-key="storeName" :value="signStoreIndex" @change="changeSignStore">
					<view class="sign-store">{{ signStores[signStoreIndex] ? signStores[signStoreIndex].storeName : '请选择门店' }} ›</view>
				</picker>
				<view class="sign-qr"><ikun-qrcode v-if="signCode" width="400" height="400" unit="rpx" :data="signCode" /></view>
				<view class="sign-help">{{ signError || (signCode ? '请会员扫描此码完成签课，二维码自动刷新' : '正在生成二维码...') }}</view>
				<view class="sign-close" @click="closeSignCode">关闭</view>
			</view>
		</view>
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
	import { getPrivateCoachWorkbench, getPrivateCoachSchedules, getPrivateCoachSignCode, confirmPrivateAppointment, reschedulePrivateAppointmentByCoach, cancelPrivateAppointmentByCoach } from '@/api/private-training.js'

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
				startDate: '',
				endDate: '',
				memberPhone: '',
				workbenchRequestSeq: 0,
                pendingAppointments: [],
                confirmingId: null,
                rescheduleVisible: false,
                rescheduling: false,
                rescheduleForm: {},
				signVisible: false,
				signStores: [],
				signStoreIndex: 0,
				signCode: '',
				signError: '',
				signTimer: null,
				signRequestSeq: 0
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
			},
			// 修改日期范围或按手机号筛选时，只展示已签课的课程；默认的今日视图保持完整。
			courseList() {
				return this.isFiltered ? this.todayAppointments.filter(item => Number(item.appointmentStatus) === 3) : this.todayAppointments;
			},
			isFiltered() {
				return this.startDate !== this.todayDate || this.endDate !== this.todayDate || !!this.memberPhone;
			},
			showCardDate() {
				return this.startDate !== this.endDate || !!this.memberPhone;
			}
		},
		onShow() {
			if (!this.startDate) this.startDate = this.todayDate;
			if (!this.endDate) this.endDate = this.todayDate;
			this.loadWorkbench();
		},
		onPullDownRefresh() {
			this.loadWorkbench(() => uni.stopPullDownRefresh());
		},
		onHide() { this.closeSignCode(); },
		onUnload() { this.closeSignCode(); this.workbenchRequestSeq += 1; },
		methods: {
			async openSignCode() {
				if (!this.isCoach || this.signVisible) return;
				const sequence = ++this.signRequestSeq;
				try {
					const res = await getPrivateCoachSchedules();
					if (sequence !== this.signRequestSeq) return;
					const stores = (res.data && res.data.stores) || [];
					if (!stores.length) { this.config.Toast('当前教练暂无所属门店'); return; }
					this.signStores = stores;
					this.signStoreIndex = 0;
					this.signVisible = true;
					this.refreshSignCode();
				} catch (e) { if (sequence === this.signRequestSeq) this.config.Toast((e && e.message) || '门店加载失败'); }
			},
			changeSignStore(event) {
				this.signStoreIndex = Number(event.detail.value);
				this.signCode = '';
				this.signError = '';
				this.signRequestSeq += 1;
				if (this.signTimer) clearTimeout(this.signTimer);
				this.refreshSignCode();
			},
			async refreshSignCode() {
				const store = this.signStores[this.signStoreIndex];
				if (!this.signVisible || !store) return;
				const sequence = ++this.signRequestSeq;
				try {
					const res = await getPrivateCoachSignCode({ storeId: store.storeId });
					if (sequence !== this.signRequestSeq || !this.signVisible) return;
					this.signCode = (res.data && res.data.code) || '';
					this.signError = '';
				} catch (e) {
					if (sequence !== this.signRequestSeq || !this.signVisible) return;
					this.signCode = '';
					this.signError = (e && e.message) || '上课码刷新失败，正在重试';
				} finally {
					if (sequence === this.signRequestSeq && this.signVisible)
						this.signTimer = setTimeout(() => this.refreshSignCode(), 2000);
				}
			},
			closeSignCode() {
				this.signVisible = false;
				this.signRequestSeq += 1;
				if (this.signTimer) clearTimeout(this.signTimer);
				this.signTimer = null;
				this.signCode = '';
			},
			changeStartDate(event) {
				const val = event && event.detail ? event.detail.value : '';
				if (!val) return;
				this.startDate = val;
				if (this.endDate && this.startDate > this.endDate) {
					this.endDate = this.startDate;
				}
				this.loadWorkbench(null, true);
			},
			changeEndDate(event) {
				const val = event && event.detail ? event.detail.value : '';
				if (!val) return;
				this.endDate = val;
				if (this.startDate && this.endDate < this.startDate) {
					this.startDate = this.endDate;
				}
				this.loadWorkbench(null, true);
			},
			searchCourses() {
				this.loadWorkbench(null, true);
			},
			clearMemberPhone() {
				this.memberPhone = '';
				this.loadWorkbench(null, true);
			},
			resetCourseFilter() {
				this.startDate = this.todayDate;
				this.endDate = this.todayDate;
				this.memberPhone = '';
				this.loadWorkbench(null, true);
			},
			shortDate(dateStr) {
				if (!dateStr) return '';
				return String(dateStr).length >= 10 ? String(dateStr).slice(5, 10) : String(dateStr);
			},
			canCancel(item) { return !!item && [1, 5].indexOf(Number(item.appointmentStatus)) >= 0; },
			cancelAppointment(item) {
				if (!this.canCancel(item)) return;
				uni.showModal({
					title: '取消预约', editable: true, placeholderText: '请输入取消原因（选填）',
					content: '', confirmText: '确认取消',
					success: async res => {
						if (!res.confirm) return;
						try {
							await cancelPrivateAppointmentByCoach({ appointmentId: item.id, cancelReason: res.content || '' });
							this.config.Toast('预约已取消'); this.loadWorkbench();
						} catch (e) { this.config.Toast((e && e.message) || '取消失败'); }
					}
				});
			},
			canReschedule(item) {
				// 与后台一致：尚未签课即可改签，不因原上课时间已过隐藏入口。
				return !!item && !!item.id && [1, 5].indexOf(Number(item.appointmentStatus)) >= 0;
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
			openTrainingPlan(item) {
                uni.navigateTo({ url: '/pagesA/private_training_plan/private_training_plan?appointmentId=' + item.id });
            },
			openAppointmentDetail(item) {
				const detail = {
					id: item.id,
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
			loadWorkbench(done, force) {
				if (this.loading && !force) {
					done && done();
					return;
				}
				const requestSeq = ++this.workbenchRequestSeq;
				this.loading = true;
				const start = this.startDate || this.todayDate;
				const end = this.endDate || start;
				const params = { date: start, startDate: start, endDate: end };
				if (this.memberPhone) params.memberPhone = this.memberPhone;
				getPrivateCoachWorkbench(params).then((res) => {
					if (requestSeq !== this.workbenchRequestSeq) return;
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
					if (requestSeq !== this.workbenchRequestSeq) return;
					this.isCoach = false;
					this.coach = null;
					this.todayAppointments = [];
                    this.pendingAppointments = [];
					this.config.Toast((e && e.message) || '教练首页加载失败');
				}).then(() => {
					if (requestSeq !== this.workbenchRequestSeq) return;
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
.training-link { display:flex; align-items:center; flex-wrap:wrap; gap:16rpx; margin-top:16rpx; font-size:24rpx; color:#ff7a2f; }
.training-link text:first-child { padding:4rpx 12rpx; border-radius:10rpx; background:#f1f2f4; color:#777; line-height:32rpx; }
.training-link text.prepared { color:#18945b; background:#e9f7ee; }
	.sign-entry { margin: 20rpx 28rpx 0; padding: 26rpx; border-radius: 20rpx; background: #FFF; color: #E15B00; font-size: 27rpx; font-weight: bold; text-align: center; }
	.sign-mask { position: fixed; z-index: 1100; inset: 0; display: flex; align-items: center; justify-content: center; padding: 30rpx; background: rgba(0,0,0,.48); }
	.sign-panel { width: 100%; padding: 34rpx; box-sizing: border-box; border-radius: 24rpx; background: #FFF; text-align: center; }
	.sign-title { font-size: 34rpx; font-weight: bold; }
	.sign-store { margin: 24rpx 0; padding: 20rpx; border-radius: 12rpx; background: #F5F5F7; font-size: 27rpx; }
	.sign-qr { display: flex; justify-content: center; min-height: 400rpx; }
	.sign-help { min-height: 50rpx; margin-top: 20rpx; color: #888; font-size: 23rpx; }
	.sign-close { margin-top: 22rpx; padding: 20rpx; border-radius: 40rpx; color: #FFF; background: #FF5617; font-size: 28rpx; }
    .reschedule-link { display: inline-block; padding: 12rpx 0 0; color: #FF5617; font-size: 23rpx; }
    .cancel-link { display: inline-block; margin-left: 24rpx; padding: 12rpx 0 0; color: #F04444; font-size: 23rpx; }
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
	.course-head-row { display: flex; align-items: center; justify-content: space-between; }
	.reset-filter { font-size: 23rpx; font-weight: 500; color: #FF5617; }
	.course-filter-card { margin-bottom: 20rpx; padding: 20rpx; background: #FFF; border-radius: 20rpx; }
	.date-range-row { display: flex; align-items: center; gap: 14rpx; }
	.date-chip-picker { flex: 1; min-width: 0; }
	.date-chip { display: flex; align-items: center; justify-content: space-between; padding: 14rpx 18rpx; background: #F5F6F8; border-radius: 14rpx; }
	.date-chip-label { color: #8A8C94; font-size: 21rpx; }
	.date-chip-val { color: #1C1D21; font-size: 24rpx; font-weight: 700; }
	.date-sep { color: #9A9BA4; font-size: 22rpx; flex: 0 0 auto; }
	.phone-search-row { display: flex; align-items: center; margin-top: 16rpx; padding: 8rpx 8rpx 8rpx 20rpx; background: #F5F6F8; border-radius: 36rpx; }
	.phone-search-input { flex: 1; min-width: 0; height: 56rpx; font-size: 24rpx; color: #1C1D21; }
	.phone-clear { margin: 0 14rpx; color: #9A9BA4; font-size: 22rpx; flex: 0 0 auto; }
	.phone-search-btn { padding: 12rpx 26rpx; background: #FF5617; color: #FFF; border-radius: 30rpx; font-size: 23rpx; font-weight: 700; flex: 0 0 auto; }
	.course-card { display: flex; align-items: center; min-height: 128rpx; margin-bottom: 18rpx; padding: 20rpx 24rpx; background: #FFF; border-radius: 22rpx; box-sizing: border-box; }
	.course-card-active { opacity: .78; }
	.course-time { display: flex; width: 102rpx; flex: 0 0 auto; flex-direction: column; align-items: center; }
	.course-date-tag { margin-bottom: 4rpx; padding: 2rpx 8rpx; border-radius: 8rpx; background: #FFF0E8; color: #FF5617; font-size: 19rpx; font-weight: 700; }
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
