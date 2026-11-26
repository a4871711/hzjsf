<template>
    <view class="student-page">
        <view v-if="loading" class="card">正在获取认证信息…</view>
        <view v-else-if="loadError" class="card" @click="load">{{loadError}}，点击重试</view>
        <template v-else>
            <view class="card status-card">
                <view class="title">{{statusText}}</view>
                <view class="hint" v-if="status === 2">认证有效期1年，有效至 {{expiresDate}}，购买支持学生价的会员卡可享优惠。</view>
                <view class="hint" v-else-if="status === 1">资料已提交，请等待后台审核。</view>
                <view class="hint" v-else-if="status === 3">驳回原因：{{rejectReason}}</view>
                <view class="hint" v-else-if="status === 4">学生身份已过期，请上传新的在读证明重新认证。</view>
                <view class="hint" v-else-if="status === 5">认证已注销，可上传在读证明重新申请。</view>
                <view class="hint" v-else-if="status === 6">认证已冻结，请联系工作人员，启用后仍按原到期日生效。</view>
                <view class="hint" v-else-if="status === 7">认证已被拉黑，暂不能享受学生价或重新申请，请联系工作人员。</view>
                <view class="hint" v-else>提交在读资料，审核通过后即可获得学生身份。</view>
            </view>
            <view class="card">
                <view class="field"><text>姓名</text><input v-model="form.realName" maxlength="50" placeholder="请输入真实姓名" :disabled="readOnly" /></view>
                <view class="field"><text>学校</text><input v-model="form.schoolName" maxlength="100" placeholder="请输入学校名称" :disabled="readOnly" /></view>
                <picker mode="date" :start="today" :value="form.graduationDate || today" :disabled="readOnly" @change="form.graduationDate = $event.detail.value">
                    <view class="field"><text>毕业日期</text><text>{{form.graduationDate || '请选择毕业日期'}}</text></view>
                </picker>
                <view class="photo-label">学生证照片</view>
                <image v-if="photo" class="photo" :src="photo" mode="aspectFit" @click="preview" />
                <button v-if="!readOnly" class="upload" :loading="uploading" :disabled="uploading || submitting" @click="choosePhoto">{{photo ? '重新上传照片' : '上传学生证照片'}}</button>
                <view class="hint">请确保姓名、学校和在读信息清晰可见。支持 JPG、PNG，大小不超过5MB。认证照片仅供本人及有权限的审核人员查看。</view>
                <view class="hint" v-if="!readOnly && photo && !form.photoKey">重新申请需上传新的认证照片。</view>
                <view class="hint" v-if="photoError">{{photoError}}</view>
            </view>
            <button v-if="!readOnly" class="submit" :loading="submitting" :disabled="submitting || uploading" @click="submit">提交认证</button>
        </template>
    </view>
</template>

<script>
import { getStudentCertification, submitStudentCertification, uploadStudentCertificate, downloadStudentCertificate } from '@/api/student-certification';

export default {
    data() {
        const now = new Date();
        const today = now.getFullYear() + '-' + String(now.getMonth() + 1).padStart(2, '0') + '-' + String(now.getDate()).padStart(2, '0');
        return {
            today, status: 0, loading: true, loadError: '', uploading: false, submitting: false,
            photo: '', photoError: '', rejectReason: '', expiresDate: '', requestVersion: 0, alive: true,
            form: { realName: '', schoolName: '', graduationDate: '', photoKey: '' }
        };
    },
    computed: {
        readOnly() { return [1, 2, 6, 7].indexOf(this.status) !== -1; },
        statusText() { return ['未认证', '待审核', '学生认证已通过', '认证未通过', '学生认证已过期', '学生认证已注销', '学生认证已冻结', '学生认证已拉黑'][this.status] || '未认证'; }
    },
    onLoad() { this.load(); },
    onUnload() { this.alive = false; this.requestVersion++; },
    methods: {
        async load() {
            const version = ++this.requestVersion;
            this.loading = true;
            this.loadError = '';
            try {
                const response = await getStudentCertification();
                if (!this.alive || version !== this.requestVersion) return;
                const data = response.data || {};
                this.status = Number(data.status || 0);
                this.rejectReason = data.rejectReason || '';
                this.expiresDate = data.expiresDate || '';
                this.form = { realName: data.realName || '', schoolName: data.schoolName || '', graduationDate: data.graduationDate || '', photoKey: '' };
                this.photo = '';
                this.photoError = '';
                if (data.id) {
                    downloadStudentCertificate().then(path => {
                        if (this.alive && version === this.requestVersion) this.photo = path;
                    }).catch(e => { if (this.alive && version === this.requestVersion) this.photoError = e.message; });
                }
            } catch (e) {
                if (this.alive && version === this.requestVersion) this.loadError = e.message || '认证状态获取失败';
            } finally {
                if (this.alive && version === this.requestVersion) this.loading = false;
            }
        },
        choosePhoto() {
            if (this.uploading || this.submitting || this.readOnly) return;
            uni.chooseImage({
                count: 1, sizeType: ['compressed'],
                success: async result => {
                    const file = result.tempFiles && result.tempFiles[0];
                    if (file && file.size > 5 * 1024 * 1024) { this.config.Toast('请上传5MB以内的照片'); return; }
                    this.uploading = true;
                    try {
                        const key = await uploadStudentCertificate(result.tempFilePaths[0]);
                        if (!this.alive) return;
                        this.requestVersion++; // 忽略此前历史照片的迟到下载结果。
                        this.form.photoKey = key;
                        this.photo = result.tempFilePaths[0];
                        this.photoError = '';
                    } catch (e) { if (this.alive) this.config.Toast(e.message || '照片上传失败'); }
                    finally { if (this.alive) this.uploading = false; }
                },
                fail: e => { if (!/cancel/.test(e.errMsg || '')) this.config.Toast('选择照片失败，请重试'); }
            });
        },
        preview() { if (this.photo) uni.previewImage({ urls: [this.photo] }); },
        async submit() {
            if (this.submitting || this.uploading || this.readOnly) return;
            if (!this.form.realName.trim() || !this.form.schoolName.trim() || !this.form.graduationDate || !this.form.photoKey) {
                this.config.Toast('请填写姓名、学校、毕业日期并上传照片'); return;
            }
            this.submitting = true;
            try {
                await submitStudentCertification(this.form);
                if (!this.alive) return;
                this.config.Toast('认证已提交，请等待审核');
                await this.load();
            } catch (e) { if (this.alive) this.config.Toast(e.message || '认证提交失败'); }
            finally { if (this.alive) this.submitting = false; }
        }
    }
};
</script>

<style lang="scss" scoped>
.student-page { padding: 28rpx; min-height: 100vh; box-sizing: border-box; background: #f5f5f5; }
.card { background: #fff; border-radius: 20rpx; padding: 30rpx; margin-bottom: 24rpx; }
.title { color: #e15b00; font-size: 34rpx; font-weight: bold; margin-bottom: 14rpx; }
.hint { color: #777; font-size: 24rpx; line-height: 1.7; margin-top: 16rpx; }
.field { display: flex; align-items: center; justify-content: space-between; padding: 26rpx 0; border-bottom: 1rpx solid #eee; font-size: 28rpx; }
.field input { width: 410rpx; text-align: right; font-size: 28rpx; }
.photo-label { margin-top: 28rpx; font-size: 28rpx; }
.photo { width: 100%; height: 360rpx; margin-top: 20rpx; background: #fafafa; }
.upload { margin-top: 24rpx; font-size: 28rpx; }
.submit { background: #e15b00; color: #fff; border-radius: 44rpx; font-size: 30rpx; }
</style>
