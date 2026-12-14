<template>
	<view class="booking-page">
		<view class="course-card">
			<view class="course-name">{{ productName }}</view>
			<view class="course-tip" v-if="coachBooking">为 {{ memberName }} 约课，提交后直接预约成功，无需会员确认，到店后请会员扫描门店上课码签课。</view>
            <view class="course-tip" v-else>提交后请联系教练确认，确保约课成功；开课前未确认将自动取消。</view>
			<view class="course-tip">每次预约消耗1节课，每 {{ lessonLimitPeriodDays }} 天最多 {{ dailyLessonLimit }} 节，每天最多 {{ maxLessonsPerDay }} 节。
			</view>
		</view>

		<view class="section">
			<view class="section-title">选择上课信息</view>
			<picker :range="coaches" range-key="coachName" :value="coachIndex" @change="onCoachChange">
				<view class="picker-row"><text>教练</text><view>{{ selectedCoach ? selectedCoach.coachName : '暂无可约教练' }}{{ coachBooking && coachIndex === 0 ? '（本人）' : '' }} ›</view></view>
			</picker>
			<picker :range="stores" range-key="storeName" :value="storeIndex"
				:disabled="loadingStores || !selectedCoach || !stores.length" @change="onStoreChange">
				<view class="picker-row"><text>上课门店</text><view>{{ storePickerText }}</view></view>
			</picker>
			<picker mode="date" :value="date" :start="coachBooking ? pastStart : today" :end="maxDate" @change="onDateChange">
				<view class="picker-row no-border"><text>上课日期</text><view>{{ date }} ›</view></view>
			</picker>
		</view>

		<view class="section">
			<view class="section-title">选择可约时段</view>
			<view class="slot-tip">先选择快捷时段，再可精确到分钟调整开始时间。<text v-if="coachBooking">教练代约可补录已过去的时间：选择 09:00 起的补录时段后，再调整开始时间。</text></view>
			<view class="slots" v-if="slots.length">
				<view class="slot" :class="{ active: slotIndex === index }" v-for="(item,index) in slots" :key="index"
					@click="selectSlot(index)">
					<text>{{ item.startTime }}-{{ item.endTime }}</text>
					<text>余 {{ item.remaining }} 个名额</text>
				</view>
			</view>
			<view class="slot-empty" v-else-if="!loadingSlots">当日暂无可约时段，请更换教练、门店或日期</view>
			<view class="slot-empty" v-else>正在查询可约时段...</view>

			<view class="custom-time" v-if="selectedBaseSlot">
				<view class="custom-time-title">精确上课时间</view>
				<picker mode="time" :value="customStartTime || selectedBaseSlot.startTime"
					:start="customPickerStart" :end="customPickerEnd" @change="onCustomTimeChange">
					<view class="custom-time-picker">
						<text>开始时间</text>
						<text>{{ customStartTime || selectedBaseSlot.startTime }} ›</text>
					</view>
				</picker>
				<view class="custom-time-result">
					结束时间 {{ customEndTime || '--' }}，课程时长 {{ slotDurationMinutes }} 分钟
				</view>
				<view class="custom-time-tip">最终以教练排班、预约间隔和已约课程校验为准。</view>
			</view>
		</view>

		<view class="submit" :class="{ disabled: submitting || !selectedSlot }" @click="confirmBook">
			{{ submitting ? '提交中...' : '确认预约' }}
		</view>
	</view>
</template>

<script>
	import {
		getPrivateCoaches,
		getPrivateAppointmentStores,
		getPrivateSlots,
		bookPrivateAppointment, getCoachBookingCoaches, getCoachBookingStores, getCoachBookingSlots, bookPrivateForMember
	} from '@/api/private-training.js'

	export default {
		data() {
			return {
				benefitId: '',
                coachBooking: false,
                memberName: '',
				productId: '',
				preferredStoreId: '',
				preferredCoachId: '',
				preferredStartTime: '',
				productName: '私教课程',
				dailyLessonLimit: 1,
				lessonLimitPeriodDays: 1,
				maxLessonsPerDay: 1,
				coaches: [],
				coachIndex: 0,
				stores: [],
				storeIndex: 0,
				date: '',
				today: '',
				pastStart: '',
				maxDate: '',
				slots: [],
				slotIndex: -1,
				customStartTime: '',
				loadingStores: false,
				loadingSlots: false,
				storeRequestSeq: 0,
				slotRequestSeq: 0,
				submitting: false
			}
		},
		computed: {
			selectedCoach() {
				return this.coaches[this.coachIndex] || null;
			},
			selectedStore() {
				return this.stores[this.storeIndex] || null;
			},
			selectedBaseSlot() {
				return this.slots[this.slotIndex] || null;
			},
			slotDurationMinutes() {
				const slot = this.selectedBaseSlot;
				if (!slot) return 60;
				const start = this.timeToMinutes(slot.startTime);
				const end = this.timeToMinutes(slot.endTime);
				return start >= 0 && end > start ? end - start : 60;
			},
			customEndTime() {
				if (!this.selectedBaseSlot) return '';
				return this.addMinutes(this.customStartTime || this.selectedBaseSlot.startTime, this.slotDurationMinutes);
			},
			customPickerStart() {
				const slot = this.selectedBaseSlot;
				const scheduleStart = slot ? (slot.scheduleStartTime || slot.startTime) : '00:00';
				if (!this.coachBooking && this.date === this.today) {
					const now = new Date();
					const nowMin = now.getHours() * 60 + now.getMinutes() + 1;
					const schedMin = this.timeToMinutes(scheduleStart);
					if (nowMin > schedMin && nowMin < 24 * 60) {
						const p = (n) => n < 10 ? '0' + n : '' + n;
						return p(Math.floor(nowMin / 60)) + ':' + p(nowMin % 60);
					}
				}
				return scheduleStart;
			},
			customPickerEnd() {
				const slot = this.selectedBaseSlot;
				if (!slot) return '23:59';
				return this.subtractMinutes(slot.scheduleEndTime || slot.endTime, this.slotDurationMinutes)
					|| slot.startTime;
			},
			selectedSlot() {
				const slot = this.selectedBaseSlot;
				if (!slot || !this.customEndTime) return null;
				return Object.assign({}, slot, {
					startTime: this.customStartTime || slot.startTime,
					endTime: this.customEndTime
				});
			},
			storePickerText() {
				if (this.loadingStores) return '正在加载门店...';
				return this.selectedStore ? this.selectedStore.storeName + ' ›' : '暂无可用门店';
			}
		},
		onLoad(options) {
			this.coachBooking = options.coachBooking === '1';
            this.memberName = this.decodeProductName(options.memberName || '会员');
            this.benefitId = options.benefitId || '';
			this.productId = options.productId || '';
			this.preferredStoreId = options.storeId || '';
			this.preferredCoachId = options.coachId || '';
			this.preferredStartTime = options.startTime || '';
			this.productName = this.decodeProductName(options.productName);
			this.dailyLessonLimit = Number(options.dailyLessonLimit || 1);
			this.lessonLimitPeriodDays = Number(options.lessonLimitPeriodDays || 1);
			this.maxLessonsPerDay = Number(options.maxLessonsPerDay || 1);
			this.today = this.formatDate(new Date());
			this.date = options.date && (this.coachBooking || options.date >= this.today) ? options.date : this.today;
			const past = new Date();
			past.setFullYear(past.getFullYear() - 1);
			this.pastStart = this.formatDate(past);
			const max = new Date();
			max.setDate(max.getDate() + 90);
			this.maxDate = this.formatDate(max);
			this.loadOptions();
		},
		methods: {
			decodeProductName(value) {
				let decoded = String(value || '私教课程');
				// 兼容路由自动解码后仍保留一层编码的历史名称；限制次数，避免误改正常包含百分号的文本。
				for (let i = 0; i < 2; i += 1) {
					try {
						const next = decodeURIComponent(decoded);
						if (next === decoded) break;
						decoded = next;
					} catch (e) {
						break;
					}
				}
				return decoded || '私教课程';
			},
			loadOptions() {
				if (!this.benefitId || !this.productId) {
					this.config.Toast('权益信息不完整');
					return;
				}
				uni.showLoading({ title: '加载中' });
				(this.coachBooking ? getCoachBookingCoaches : getPrivateCoaches)({ benefitId: this.benefitId }).then((res) => {
					this.coaches = res.data || [];
					const preferredIndex = this.coaches.findIndex(item => String(item.id) === String(this.preferredCoachId));
					this.coachIndex = preferredIndex >= 0 ? preferredIndex : 0;
					if (this.preferredCoachId && preferredIndex < 0) this.config.Toast('该教练当前不可约，请选择其他教练');
					uni.hideLoading();
					if (!this.selectedCoach) {
						this.clearStoresAndSlots();
						return;
					}
					this.loadStores(this.preferredStoreId);
				}).catch((e) => {
					uni.hideLoading();
					this.coaches = [];
					this.clearStoresAndSlots();
					this.config.Toast((e && e.message) || '可约信息加载失败');
				});
			},
			onCoachChange(e) {
				const previousStoreId = this.selectedStore ? this.selectedStore.storeId : '';
				this.coachIndex = Number(e.detail.value || 0);
				this.loadStores(previousStoreId);
			},
			onStoreChange(e) {
				this.storeIndex = Number(e.detail.value || 0);
				this.loadSlots();
			},
			onDateChange(e) {
				this.date = e.detail.value;
				this.loadSlots();
			},
			clearStoresAndSlots() {
				this.storeRequestSeq += 1;
				this.slotRequestSeq += 1;
				this.stores = [];
				this.storeIndex = 0;
				this.slots = [];
				this.slotIndex = -1;
				this.customStartTime = '';
				this.loadingStores = false;
				this.loadingSlots = false;
			},
			loadStores(preferredStoreId) {
				const coach = this.selectedCoach;
				this.slotRequestSeq += 1;
				this.slots = [];
				this.slotIndex = -1;
				this.customStartTime = '';
				this.loadingSlots = false;
				this.stores = [];
				this.storeIndex = 0;
				if (!coach) {
					this.loadingStores = false;
					return;
				}
				const requestSeq = ++this.storeRequestSeq;
				this.loadingStores = true;
				(this.coachBooking ? getCoachBookingStores : getPrivateAppointmentStores)({
					benefitId: this.benefitId,
					coachId: coach.id
				}).then((res) => {
					if (requestSeq !== this.storeRequestSeq) return;
					this.stores = res.data || [];
					const preferred = String(preferredStoreId || '');
					const index = this.stores.findIndex((item) => String(item.storeId) === preferred);
					this.storeIndex = index >= 0 ? index : 0;
					this.loadingStores = false;
					this.loadSlots();
				}).catch((e) => {
					if (requestSeq !== this.storeRequestSeq) return;
					this.loadingStores = false;
					this.stores = [];
					this.storeIndex = 0;
					this.config.Toast((e && e.message) || '门店加载失败');
				});
			},
			loadSlots() {
				this.slots = [];
				this.slotIndex = -1;
				this.customStartTime = '';
				if (!this.selectedCoach || !this.selectedStore || !this.date) {
					this.slotRequestSeq += 1;
					this.loadingSlots = false;
					return;
				}
				const requestSeq = ++this.slotRequestSeq;
				this.loadingSlots = true;
				(this.coachBooking ? getCoachBookingSlots : getPrivateSlots)({
					benefitId: this.benefitId,
					coachId: this.selectedCoach.id,
					storeId: this.selectedStore.storeId,
					date: this.date
				}).then((res) => {
					if (requestSeq !== this.slotRequestSeq) return;
					this.slots = res.data || [];
					if (this.preferredStartTime) {
						const preferredIndex = this.slots.findIndex(item => item.startTime === this.preferredStartTime);
						if (preferredIndex >= 0) this.selectSlot(preferredIndex);
						this.preferredStartTime = '';
					}
					this.loadingSlots = false;
				}).catch((e) => {
					if (requestSeq !== this.slotRequestSeq) return;
					this.loadingSlots = false;
					this.config.Toast((e && e.message) || '时段加载失败');
				});
			},
			selectSlot(index) {
				const slot = this.slots[index];
				if (!slot) return;
				this.slotIndex = index;
				this.customStartTime = slot.startTime;
			},
			isPastSlot(dateStr, timeStr) {
				if (!dateStr || !timeStr) return false;
				const target = new Date(String(dateStr).replace(/-/g, '/') + ' ' + timeStr + ':00');
				return !isNaN(target.getTime()) && target.getTime() <= Date.now();
			},
			onCustomTimeChange(e) {
				const startTime = e && e.detail ? e.detail.value : '';
				if (!this.coachBooking && this.isPastSlot(this.date, startTime)) {
					this.config.Toast('不可预约已过去的时间段');
					return;
				}
				if (!this.addMinutes(startTime, this.slotDurationMinutes)) {
					this.config.Toast('课程结束时间不能跨天');
					return;
				}
				this.customStartTime = startTime;
			},
			confirmBook() {
				if (this.submitting || !this.selectedSlot || !this.selectedCoach || !this.selectedStore) return;
				const slot = this.selectedSlot;
				if (!this.coachBooking && this.isPastSlot(slot.date || this.date, slot.startTime)) {
					this.config.Toast('不可预约已过去的时间段');
					return;
				}
				uni.showModal({
					title: '确认预约',
					content: this.date + ' ' + slot.startTime + '-' + slot.endTime + '\n' + this.selectedCoach.coachName + ' · ' + this.selectedStore.storeName + (this.coachBooking ? '\n到店后请会员扫描门店上课码签课。' : ''),
					confirmText: '确认预约',
					success: (res) => {
						if (res.confirm) this.submitBook();
					}
				});
			},
			submitBook() {
				if (this.submitting || !this.selectedSlot || !this.selectedCoach) return;
                const slot = this.selectedSlot;
				this.submitting = true;
				(this.coachBooking ? bookPrivateForMember : bookPrivateAppointment)({
					benefitId: this.benefitId,
					coachId: this.selectedCoach.id,
					storeId: slot.storeId,
					date: slot.date || this.date,
					startTime: slot.startTime,
					endTime: slot.endTime
				}).then((res) => {
					this.submitting = false;
					const appointment = res.data || {};
					const pendingConfirm = Number(appointment.appointmentStatus) === 5;
					this.config.Toast(pendingConfirm ? '已提交，请联系教练确认' : '预约成功');
					setTimeout(() => {
                        if (this.coachBooking) uni.navigateBack();
                        else uni.redirectTo({ url: '/pagesA/private_appointment/private_appointment' });
                    }, 800);
				}).catch((e) => {
					this.submitting = false;
					this.config.Toast((e && e.message) || '预约失败');
					this.loadSlots();
				});
			},
			formatDate(date) {
				const p = (n) => n < 10 ? '0' + n : '' + n;
				return date.getFullYear() + '-' + p(date.getMonth() + 1) + '-' + p(date.getDate());
			},
			timeToMinutes(time) {
				const parts = String(time || '').split(':');
				if (parts.length !== 2) return -1;
				const hour = Number(parts[0]);
				const minute = Number(parts[1]);
				if (isNaN(hour) || isNaN(minute) || hour < 0 || hour > 23 || minute < 0 || minute > 59) return -1;
				return hour * 60 + minute;
			},
			addMinutes(time, minutes) {
				const start = this.timeToMinutes(time);
				const duration = Number(minutes || 0);
				const total = start + duration;
				if (start < 0 || duration <= 0 || total >= 24 * 60) return '';
				const p = (n) => n < 10 ? '0' + n : '' + n;
				return p(Math.floor(total / 60)) + ':' + p(total % 60);
			},
			subtractMinutes(time, minutes) {
				const end = this.timeToMinutes(time);
				const duration = Number(minutes || 0);
				const total = end - duration;
				if (end < 0 || duration <= 0 || total < 0) return '';
				const p = (n) => n < 10 ? '0' + n : '' + n;
				return p(Math.floor(total / 60)) + ':' + p(total % 60);
			}
		}
	}
</script>

<style lang="scss" scoped>
	page { background: #F4F4F4; }
	.booking-page { min-height: 100vh; padding: 24rpx 24rpx 50rpx; background: #F4F4F4; box-sizing: border-box; }
	.course-card { padding: 32rpx; color: #FFF; background: linear-gradient(135deg, #FF8A3D, #E15B00); border-radius: 20rpx; }
	.course-name { font-size: 34rpx; font-weight: 900; }
	.course-tip { margin-top: 12rpx; opacity: .92; font-size: 23rpx; line-height: 38rpx; }
	.section { margin-top: 20rpx; padding: 28rpx; background: #FFF; border-radius: 20rpx; }
	.section-title { padding-left: 14rpx; border-left: 6rpx solid #E15B00; color: #222; font-size: 30rpx; font-weight: 800; }
	.picker-row { display: flex; min-height: 90rpx; align-items: center; border-bottom: 1rpx solid #EEE; color: #666; font-size: 26rpx; }
	.picker-row.no-border { border-bottom: none; }
	.picker-row view { flex: 1; margin-left: 30rpx; color: #222; text-align: right; }
	.slot-tip { margin-top: 18rpx; color: #999; font-size: 22rpx; line-height: 34rpx; }
	.slots { display: flex; flex-wrap: wrap; margin-top: 20rpx; }
	.slot { width: calc(50% - 10rpx); min-height: 100rpx; margin: 0 20rpx 20rpx 0; display: flex; flex-direction: column; align-items: center; justify-content: center; color: #555; background: #F7F7F7; border: 2rpx solid transparent; border-radius: 14rpx; font-size: 25rpx; box-sizing: border-box; }
	.slot:nth-child(2n) { margin-right: 0; }
	.slot text:last-child { margin-top: 8rpx; color: #999; font-size: 20rpx; }
	.slot.active { color: #E15B00; background: #FFF3EB; border-color: #E15B00; }
	.slot.active text:last-child { color: #E15B00; }
	.slot-empty { padding: 70rpx 20rpx; color: #999; text-align: center; font-size: 24rpx; line-height: 40rpx; }
	.custom-time { margin-top: 8rpx; padding: 24rpx; background: #FFF7F1; border: 2rpx solid #FFD8BF; border-radius: 14rpx; }
	.custom-time-title { color: #333; font-size: 27rpx; font-weight: 800; }
	.custom-time-picker { min-height: 78rpx; display: flex; align-items: center; justify-content: space-between; color: #666; font-size: 25rpx; border-bottom: 1rpx solid #F1D8C8; }
	.custom-time-picker text:last-child { color: #E15B00; font-size: 28rpx; font-weight: 700; }
	.custom-time-result { margin-top: 18rpx; color: #444; font-size: 24rpx; }
	.custom-time-tip { margin-top: 12rpx; color: #999; font-size: 21rpx; line-height: 32rpx; }
	.submit { height: 88rpx; margin-top: 28rpx; display: flex; align-items: center; justify-content: center; color: #FFF; background: linear-gradient(90deg, #FF8A3D, #E15B00); border-radius: 44rpx; font-size: 29rpx; font-weight: 800; }
	.submit.disabled { opacity: .5; }
</style>
