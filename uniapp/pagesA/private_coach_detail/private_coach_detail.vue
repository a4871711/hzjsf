<template>
	<view class="coach-detail-page">
		<view v-if="loaded && coach" class="detail-content">
			<view class="profile-card">
				<image v-if="coach.avatarUrl" class="profile-avatar" :src="coach.avatarUrl" mode="aspectFill"></image>
				<view v-else class="profile-avatar profile-avatar-fallback">{{ coachInitial(coach.coachName) }}</view>
				<view class="profile-main">
					<view class="profile-name">{{ coach.coachName || '教练' }}</view>
					<view class="tag-row">
						<text class="tag tag-gray">{{ coachTypeText(coach.coachType) }}</text>
						<text class="tag tag-blue" v-if="coach.coachLevel">{{ coach.coachLevel }}</text>
					</view>
					<view class="coach-no" v-if="coach.coachNo">编号：{{ coach.coachNo }}</view>
				</view>
			</view>

			<view class="stat-card">
				<view><text>{{ coach.totalLessonCount || 0 }}</text><text>累计课次</text></view>
				<view><text>{{ scoreText(coach.comprehensiveScore) }}</text><text>综合评分</text></view>
				<view><text>{{ coach.positiveRate == null ? '100' : coach.positiveRate }}%</text><text>好评率</text></view>
				<view><text>{{ coach.commentCount || 0 }}</text><text>评价数</text></view>
			</view>

			<view class="info-card">
				<view class="info-row">
					<text class="info-label">手机号</text>
					<text class="info-value">{{ coach.mobile || '暂无手机号' }}</text>
				</view>
				<view class="info-row">
					<text class="info-label">所属门店</text>
					<text class="info-value info-value-multi">{{ coach.storeNames || '暂无门店信息' }}</text>
				</view>
			</view>

			<view class="section-card">
				<view class="section-title">教练简介</view>
				<view class="paragraph">{{ coach.intro || '暂无教练简介' }}</view>
			</view>

			<view class="section-card" v-if="certificateImages.length">
				<view class="section-title">资质证书</view>
				<view class="certificate-grid">
					<image v-for="(url, index) in certificateImages" :key="url + index" class="certificate" :src="url"
						mode="aspectFill" @click="previewCertificates(index)"></image>
				</view>
			</view>

			<view class="section-card">
				<view class="section-title">约课</view>
				<picker :range="bookableCourses" range-key="productName" :value="courseIndex" :disabled="!bookableCourses.length" @change="changeCourse">
					<view class="info-row"><text class="info-label">上课课程</text><text class="info-value">{{ !isLoggedIn() ? '登录后查看已购课程' : (benefitsLoading ? '查询已购课程中...' : (selectedCourse ? selectedCourse.productName : '暂无已购课程')) }} ›</text></view>
				</picker>
				<view class="section-empty retry" v-if="benefitsError" @click="loadBenefits">{{ benefitsError }}，点击重试</view>
				<view class="book-action" :class="{ disabled: isLoggedIn() && (benefitsLoading || !selectedCourse || bookingBusy) }" @click="bookSelectedCourse">{{ !isLoggedIn() ? '登录后约课' : (bookingBusy ? '跳转中...' : '立即约课') }}</view>
			</view>

			<view class="section-card course-section">
				<view class="section-title">课程</view>
				<private-course-card v-for="item in courses" :key="item.id" :item="item" @select="openCourse" />
				<view class="section-empty" v-if="courseLoading">课程加载中...</view>
				<view class="section-empty retry" v-else-if="courseError" @click="loadCourses">{{ courseError }}，点击重试</view>
				<view class="section-empty" v-else-if="!courses.length">当前门店暂无课程</view>
				<view class="section-empty retry" v-else-if="!courseNoMore" @click="loadCourses">加载更多课程</view>
			</view>

			<view class="section-card" v-if="studentCases.length">
				<view class="section-title">学员案例</view>
				<view class="case-item" v-for="(item, index) in studentCases" :key="index">
					<view class="case-images"><image :src="item.beforeUrl" mode="aspectFill"></image><image :src="item.afterUrl" mode="aspectFill"></image></view>
					<view class="case-label"><text>训前</text><text>训后</text></view>
					<view class="paragraph" v-if="item.description">{{ item.description }}</view>
				</view>
			</view>

			<view class="section-card">
				<view class="section-title">评价（{{ coach.commentCount || 0 }}）</view>
				<view class="section-empty" v-if="!comments.length && !commentsLoading && !commentsError">暂无评价</view>
				<view class="comment-item" v-for="item in comments" :key="item.id">
					<view><text>{{ item.memberNickname || '会员' }}</text><text>{{ item.score }}分</text></view>
					<view>{{ item.commentContent || '用户未填写文字评价' }}</view>
					<text>{{ item.commentDate }}</text>
				</view>
                <view class="section-empty" v-if="commentsLoading">评价加载中...</view>
                <view class="section-empty retry" v-else-if="commentsError" @click="loadComments">{{ commentsError }}，点击重试</view>
                <view class="section-empty retry" v-else-if="!commentsNoMore" @click="loadComments">加载更多评价</view>
			</view>

		</view>

		<view class="loading-state" v-else-if="!loaded">教练资料加载中...</view>
		<view class="empty-state" v-else>{{ error || '暂时无法查看该教练资料' }}</view>
	</view>
</template>

<script>
	import { getStorePrivateCoachDetail, getPrivateProductList, getPrivateBenefits, getPrivateCoachComments } from '@/api/private-training.js'
	import PrivateCourseCard from '@/components/private-course-card.vue'

	export default {
		components: { PrivateCourseCard },
		data() {
			return {
				coachId: '',
				storeId: '',
				coach: null,
                comments: [], commentsPage: 1, commentsLoading: false, commentsNoMore: false,
                commentsError: '', commentsRequestSequence: 0,
				loaded: false,
				error: '',
				courses: [],
				coursePage: 1,
				courseIndex: 0,
				benefits: [],
				benefitsLoading: false,
				benefitRequestSequence: 0,
				courseLoading: false,
				courseNoMore: false,
				courseError: '',
				courseRequestSequence: 0,
				detailRequestSequence: 0,
				benefitsError: '',
				bookingBusy: false
			}
		},
		computed: {
			bookableCourses() {
				const seen = {};
				return this.benefits.filter(item => {
					if (Number(item.status) !== 1 ||
						(Number(item.lessonLimitType) !== 2 && Number(item.remainingLessons) <= 0) ||
						(Number(item.orderSource) === 1 && String(item.coachId) !== String(this.coachId)) ||
						seen[String(item.productId)]) return false;
					seen[String(item.productId)] = true;
					return true;
				}).map(item => ({
					id: item.productId,
					productName: item.productName,
					benefitId: item.benefitId,
					lessonLimitPeriodDays: item.lessonLimitPeriodDays,
					dailyLessonLimit: item.dailyLessonLimit,
					maxLessonsPerDay: item.maxLessonsPerDay
				}));
			},
			selectedCourse() { return this.bookableCourses[this.courseIndex] || null; },
			certificateImages() {
				const raw = this.coach && this.coach.certificateUrls;
				if (Array.isArray(raw)) return raw.filter(Boolean);
				if (typeof raw !== 'string' || !raw.trim()) return [];
				try {
					const parsed = JSON.parse(raw);
					return Array.isArray(parsed) ? parsed.filter(Boolean) : [];
				} catch (e) {
					return [];
				}
			},
			studentCases() {
				const raw = this.coach && this.coach.studentCasesJson;
				if (Array.isArray(raw)) return raw.filter(item => item && item.beforeUrl && item.afterUrl);
				try { return JSON.parse(raw || '[]').filter(item => item && item.beforeUrl && item.afterUrl); } catch (e) { return []; }
			}
		},
		onLoad(options) {
			this.coachId = options.coachId || '';
			this.storeId = options.storeId || '';
			this.loadDetail();
		},
		onShow() {
			if (this.loaded && this.coach) {
				this.loadDetail(true);
				if (this.isLoggedIn()) this.loadBenefits();
			}
		},
		onReachBottom() { if (this.loaded && this.coach) this.loadComments(); },
		onUnload() {
            this.commentsRequestSequence += 1;
			this.detailRequestSequence += 1;
			this.benefitRequestSequence += 1;
			this.courseRequestSequence += 1;
		},
		methods: {
			isLoggedIn() { return !!uni.getStorageSync('token'); },
			coachTypeText(type) { return Number(type) === 2 ? '自由教练' : Number(type) === 3 ? '伴练' : '私教'; },
			scoreText(value) { return Number(value == null ? 5 : value).toFixed(1); },
			loadDetail(refreshOnly) {
				if (!this.coachId || !this.storeId) {
					this.error = '缺少教练或门店信息';
					this.loaded = true;
					return;
				}
				const sequence = ++this.detailRequestSequence;
				getStorePrivateCoachDetail({ coachId: this.coachId, storeId: this.storeId }).then((res) => {
					if (sequence !== this.detailRequestSequence) return;
					this.coach = res.data || null;
                    this.commentsRequestSequence += 1;
                    this.commentsLoading = false;
                    this.commentsError = '';
                    this.comments = (this.coach && this.coach.comments) || [];
                    this.commentsPage = 2;
                    this.commentsNoMore = !this.coach || this.comments.length >= Number(this.coach.commentCount || 0);
					if (this.coach && !refreshOnly) {
						this.loadCourses();
						if (this.isLoggedIn()) this.loadBenefits();
					}
				}).catch((e) => {
					if (sequence !== this.detailRequestSequence) return;
					this.error = (e && e.message) || '教练资料加载失败';
				}).finally(() => {
					if (sequence === this.detailRequestSequence) this.loaded = true;
				});
			},
            loadComments() {
                if (!this.coach || this.commentsLoading || this.commentsNoMore) return;
                const sequence = ++this.commentsRequestSequence;
                this.commentsLoading = true;
                this.commentsError = '';
                getPrivateCoachComments({ coachId: this.coachId, storeId: this.storeId,
                    page: this.commentsPage, limit: 10 }).then(res => {
                    if (sequence !== this.commentsRequestSequence) return;
                    const data = res.data || {};
                    const rows = data.list || [];
                    const existing = new Set(this.comments.map(item => String(item.id)));
                    this.comments = this.comments.concat(rows.filter(item => !existing.has(String(item.id))));
                    this.coach.commentCount = Number(data.totalCount || 0);
                    this.commentsNoMore = rows.length < 10 || this.commentsPage * 10 >= this.coach.commentCount;
                    this.commentsPage += 1;
                }).catch(e => {
                    if (sequence === this.commentsRequestSequence) this.commentsError = e.message || '评价加载失败';
                }).finally(() => {
                    if (sequence === this.commentsRequestSequence) this.commentsLoading = false;
                });
            },
			loadCourses() {
				if (this.courseLoading || this.courseNoMore) return;
				const sequence = ++this.courseRequestSequence;
				this.courseLoading = true;
				this.courseError = '';
				getPrivateProductList({ storeId: this.storeId, page: this.coursePage, limit: 10 }).then((res) => {
					if (sequence !== this.courseRequestSequence) return;
					const data = res.data || {};
					const rows = data.list || [];
					this.courses = this.courses.concat(rows);
					this.courseNoMore = data.totalCount != null ? this.courses.length >= Number(data.totalCount) : rows.length < 10;
					this.coursePage += 1;
				}).catch((e) => {
					if (sequence === this.courseRequestSequence) this.courseError = (e && e.message) || '课程加载失败';
				}).finally(() => {
					if (sequence === this.courseRequestSequence) this.courseLoading = false;
				});
			},
			async loadBenefits() {
				const sequence = ++this.benefitRequestSequence;
				this.benefitsLoading = true;
				this.benefitsError = '';
				try {
					const all = [];
					let page = 1;
					while (true) {
						const res = await getPrivateBenefits({ page, limit: 100 });
						if (sequence !== this.benefitRequestSequence) return;
						const data = res.data || {};
						const rows = data.list || [];
						all.push(...rows);
						if (rows.length < 100 || (data.totalCount != null && all.length >= Number(data.totalCount))) break;
						page += 1;
					}
					this.benefits = all;
					this.courseIndex = 0;
				} catch (e) {
					if (sequence === this.benefitRequestSequence) this.benefitsError = (e && e.message) || '已购课程查询失败';
				} finally {
					if (sequence === this.benefitRequestSequence) this.benefitsLoading = false;
				}
			},
			openCourse(item) {
				uni.navigateTo({ url: '/pagesA/private_course_detail/private_course_detail?id=' + encodeURIComponent(item.id) + '&storeId=' + encodeURIComponent(this.storeId) });
			},
			bookSelectedCourse() {
				if (!this.isLoggedIn()) {
					this.config.Toast('请先登录后约课');
					uni.navigateTo({ url: '/pagesA/login/login' });
					return;
				}
				const course = this.selectedCourse;
				if (this.bookingBusy || this.benefitsLoading) return;
				if (!course) {
					this.config.Toast('请先选择已购课程');
					return;
				}
				this.bookingBusy = true;
				const query = [
					'benefitId=' + encodeURIComponent(course.benefitId),
					'productId=' + encodeURIComponent(course.id),
					'coachId=' + encodeURIComponent(this.coachId),
					'storeId=' + encodeURIComponent(this.storeId),
					'productName=' + encodeURIComponent(course.productName || '私教课程'),
					'lessonLimitPeriodDays=' + (course.lessonLimitPeriodDays || 1),
					'dailyLessonLimit=' + (course.dailyLessonLimit || 1),
					'maxLessonsPerDay=' + (course.maxLessonsPerDay || 1)
				];
				uni.navigateTo({
					url: '/pagesA/private_booking/private_booking?' + query.join('&'),
					fail: () => this.config.Toast('打开预约页失败'),
					complete: () => { this.bookingBusy = false; }
				});
			},
			changeCourse(e) {
				this.courseIndex = Number(e.detail.value);
			},
			coachInitial(name) {
				return String(name || '教').slice(0, 1);
			},
			previewCertificates(index) {
				uni.previewImage({ current: this.certificateImages[index], urls: this.certificateImages });
			}
		}
	}
</script>

<style lang="scss" scoped>
	page { background: #F5F5F7; }
	.coach-detail-page { min-height: 100vh; padding: 24rpx; background: #F5F5F7; box-sizing: border-box; }
	.detail-content { padding-bottom: 32rpx; }
	.profile-card, .info-card, .section-card { margin-bottom: 20rpx; border-radius: 22rpx; background: #FFF; box-shadow: 0 8rpx 28rpx rgba(35, 36, 42, .04); }
	.stat-card { display: flex; margin-bottom: 20rpx; padding: 24rpx 10rpx; border-radius: 22rpx; background: #FFF; }
	.stat-card view { flex: 1; text-align: center; }
	.stat-card text { display: block; color: #22232A; font-size: 29rpx; font-weight: 800; }
	.stat-card text + text { margin-top: 8rpx; color: #999; font-size: 20rpx; font-weight: 400; }
	.profile-card { display: flex; padding: 30rpx 26rpx; align-items: center; }
	.profile-avatar { width: 144rpx; height: 144rpx; flex-shrink: 0; border-radius: 72rpx; background: #E9EAED; }
	.profile-avatar-fallback { display: flex; align-items: center; justify-content: center; color: #398FEA; background: #DDEBFA; font-size: 48rpx; font-weight: 800; }
	.profile-main { min-width: 0; margin-left: 26rpx; }
	.profile-name { color: #22232A; font-size: 38rpx; line-height: 52rpx; font-weight: 800; }
	.tag-row { display: flex; margin-top: 16rpx; }
	.tag { margin-right: 10rpx; padding: 6rpx 14rpx; border-radius: 8rpx; font-size: 21rpx; line-height: 28rpx; }
	.tag-gray { color: #777984; background: #F0F1F4; }
	.tag-blue { color: #2C8FEA; background: #E7F3FF; }
	.coach-no { margin-top: 15rpx; color: #A0A1A9; font-size: 22rpx; }
	.info-card { padding: 0 26rpx; }
	.info-row { display: flex; min-height: 88rpx; padding: 20rpx 0; align-items: center; border-bottom: 1rpx solid #F0F0F2; box-sizing: border-box; }
	.info-row:last-child { border-bottom: 0; }
	.info-label { width: 150rpx; flex-shrink: 0; color: #8F919B; font-size: 25rpx; }
	.info-value { flex: 1; color: #303139; font-size: 26rpx; text-align: right; }
	.info-value-multi { line-height: 38rpx; }
	.section-card { padding: 28rpx 26rpx; }
	.section-title { color: #22232A; font-size: 29rpx; line-height: 42rpx; font-weight: 800; }
	.paragraph { margin-top: 18rpx; color: #666872; font-size: 26rpx; line-height: 42rpx; white-space: pre-wrap; }
	.certificate-grid { display: flex; flex-wrap: wrap; margin-top: 20rpx; }
	.certificate { width: 205rpx; height: 205rpx; margin: 0 16rpx 16rpx 0; border-radius: 12rpx; background: #F0F0F2; }
	.comment-item { padding: 20rpx 0; border-bottom: 1rpx solid #F0F0F2; color: #333; font-size: 25rpx; }
	.comment-item > text { display: block; margin-top: 8rpx; color: #999; font-size: 21rpx; }
	.course-section { padding: 28rpx 12rpx 8rpx; }
	.course-section > .section-title { margin: 0 14rpx 20rpx; }
	.section-empty { padding: 30rpx 10rpx; color: #999; text-align: center; font-size: 24rpx; line-height: 38rpx; }
	.retry { color: #FF541A; }
	.book-action { margin-top: 22rpx; padding: 20rpx; color: #FFF; background: #FF541A; border-radius: 40rpx; text-align: center; font-size: 28rpx; }
	.book-action.disabled { opacity: .45; }
	.case-item { margin-top: 22rpx; }
	.case-images, .case-label { display: flex; gap: 16rpx; }
	.case-images image { width: calc(50% - 8rpx); height: 240rpx; border-radius: 12rpx; background: #EEE; }
	.case-label text { width: calc(50% - 8rpx); color: #999; text-align: center; font-size: 21rpx; }
	.comment-item > view:first-child { display: flex; justify-content: space-between; font-weight: 700; }
	.comment-item > view:nth-child(2) { margin-top: 10rpx; color: #666; line-height: 38rpx; }
	.loading-state, .empty-state { display: flex; min-height: 600rpx; align-items: center; justify-content: center; color: #A0A1A9; font-size: 26rpx; }
	.empty-state { color: #FF541A; }
</style>
