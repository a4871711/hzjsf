<template>
  <view class="plan-page">
    <view v-if="loading" class="empty">加载中…</view>
    <view v-else-if="!loaded" class="empty" @click="load">{{ error }}，点击重试</view>
    <block v-else>
      <view class="card">
        <view class="title">{{ appointment.memberName || '会员' }} · {{ appointment.productName || '私教课' }}</view>
        <view class="meta">{{ appointment.appointmentDate }} {{ appointment.startTime }}—{{ appointment.endTime }}</view>
        <view class="meta">{{ appointment.coachName }} · {{ appointment.storeName }}</view>
        <view class="meta">预约号：{{ appointment.appointmentNo }}</view>
        <text class="badge">{{ version ? '已备课' : '未备课' }}</text>
      </view>
      <view class="card">
        <view class="title">课前情况</view>
        <view class="field" v-for="field in preFields" :key="field.key">
          <text class="label">{{ field.label }}</text>
          <textarea v-if="editing" v-model="form[field.key]" auto-height :maxlength="500" placeholder="请输入" :disabled="saving" />
          <text v-else class="value">{{ form[field.key] || '未填写' }}</text>
        </view>
      </view>
      <view class="card">
        <view class="title">训练动作</view>
        <view class="entry" v-for="(item, index) in form.actions" :key="index">
          <view class="entry-head"><text>动作 {{ index + 1 }}</text><text v-if="editing" class="remove" @click="remove('actions', index)">删除</text></view>
          <view class="field" v-for="field in actionFields" :key="field.key">
            <text class="label">{{ field.label }}</text>
            <textarea v-if="editing" v-model="item[field.key]" auto-height :maxlength="500" placeholder="请输入" :disabled="saving" />
            <text v-else class="value">{{ item[field.key] || '未填写' }}</text>
          </view>
        </view>
        <view v-if="!form.actions.length && !editing" class="meta">未填写</view>
        <button v-if="editing" class="add" :disabled="saving" @click="add('actions')">＋ 添加训练动作</button>
      </view>
      <view class="card">
        <view class="title">训练结果</view>
        <textarea v-if="editing" v-model="form.result" class="long-text" auto-height :maxlength="2000" placeholder="填写训练完成情况" :disabled="saving" />
        <text v-else class="value">{{ form.result || '未填写' }}</text>
        <view class="field intensity"><text class="label">运动强度</text>
          <view v-if="editing" class="choices"><text v-for="level in levels" :key="level" :class="{ selected: form.intensity === level }" @click="chooseLevel(level)">{{ level }}</text></view>
          <text v-else>{{ form.intensity || '未填写' }}</text>
        </view>
      </view>
      <view class="card">
        <view class="title">有氧运动</view>
        <view class="entry" v-for="(item, index) in form.cardio" :key="index">
          <view class="entry-head"><text>有氧 {{ index + 1 }}</text><text v-if="editing" class="remove" @click="remove('cardio', index)">删除</text></view>
          <view class="field" v-for="field in cardioFields" :key="field.key">
            <text class="label">{{ field.label }}</text>
            <textarea v-if="editing" v-model="item[field.key]" auto-height :maxlength="500" :placeholder="field.placeholder || '请输入'" :disabled="saving" />
            <text v-else class="value">{{ item[field.key] || '未填写' }}</text>
          </view>
        </view>
        <view v-if="!form.cardio.length && !editing" class="meta">未填写</view>
        <button v-if="editing" class="add" :disabled="saving" @click="add('cardio')">＋ 添加有氧运动</button>
      </view>
      <view class="card">
        <view class="title">下次课程目标计划</view>
        <textarea v-if="editing" v-model="form.nextPlan" class="long-text" auto-height :maxlength="2000" placeholder="填写下次课程计划" :disabled="saving" />
        <text v-else class="value">{{ form.nextPlan || '未填写' }}</text>
        <view class="field"><text class="label">时间</text>
          <input v-if="editing" v-model="form.nextTime" :maxlength="100" placeholder="例如：10月08日 14:00" :disabled="saving" />
          <text v-else class="value">{{ form.nextTime || '未填写' }}</text>
        </view>
        <view class="meta" v-if="updatedAt">最近保存：{{ updatedAt }}</view>
      </view>
      <view class="footer" v-if="editable">
        <button v-if="editing" class="primary" :loading="saving" :disabled="saving" @click="save">保存</button>
        <button v-else class="primary" @click="editing = true">编辑计划</button>
      </view>
      <view v-else class="empty">当前预约仅可查看训练计划</view>
    </block>
  </view>
</template>
<script>
import { getTrainingPlan, saveTrainingPlan } from '@/api/private-training-plan';
const preFields = [
  { key: 'physical', label: '课前体能查询' }, { key: 'sleep', label: '睡眠情况' },
  { key: 'precautions', label: '注意事项' }, { key: 'diet', label: '饮食情况' },
  { key: 'warmup', label: '热身项目' }, { key: 'pain', label: '肌肉疼痛' },
  { key: 'stretch', label: '伸展部位' }, { key: 'target', label: '目标肌群' }
];
const actionFields = [{ key: 'part', label: '训练部位' }, { key: 'sets', label: '组数' }, { key: 'comment', label: '训练评语' }];
const cardioFields = [
  { key: 'name', label: '有氧运动' }, { key: 'duration', label: '持续时间', placeholder: '例如：20分钟' },
  { key: 'distance', label: '距离', placeholder: '例如：2公里' }, { key: 'speed', label: '速度/阻力' },
  { key: 'calories', label: '卡路里', placeholder: '例如：120千卡' }
];
function emptyForm() {
  const form = { actions: [], cardio: [], result: '', intensity: '', nextPlan: '', nextTime: '' };
  preFields.forEach(field => { form[field.key] = ''; });
  return form;
}
export default {
  data() {
    return { appointmentId: '', appointment: {}, form: emptyForm(), version: 0, updatedAt: '',
      editing: false, editable: false, loading: true, loaded: false, saving: false, error: '',
      preFields, actionFields, cardioFields, levels: ['一般', '适中', '很累'], requestSeq: 0 };
  },
  onLoad(options) { this.appointmentId = options.appointmentId || ''; this.load(); },
  onUnload() { this.requestSeq++; },
  methods: {
    async load() {
      const seq = ++this.requestSeq;
      this.loading = true;
      try {
        const data = await getTrainingPlan(this.appointmentId);
        if (seq !== this.requestSeq) return;
        this.appointment = data.appointment;
        this.version = data.version;
        this.updatedAt = data.updatedAt || '';
        this.form = Object.assign(emptyForm(), data.content || {});
        this.editable = data.editable;
        this.editing = !data.version && data.editable;
        this.loaded = true;
      } catch (e) {
        if (seq !== this.requestSeq) return;
        this.error = e.message || '加载失败';
      } finally { if (seq === this.requestSeq) this.loading = false; }
    },
    add(key) {
      if (this.saving) return;
      if (this.form[key].length >= 30) return uni.showToast({ title: '最多添加30条', icon: 'none' });
      const item = {};
      (key === 'actions' ? actionFields : cardioFields).forEach(field => { item[field.key] = ''; });
      this.form[key].push(item);
    },
    remove(key, index) { if (!this.saving) this.form[key].splice(index, 1); },
    chooseLevel(level) { if (!this.saving) this.form.intensity = this.form.intensity === level ? '' : level; },
    async save() {
      if (this.saving) return;
      const content = JSON.parse(JSON.stringify(this.form));
      ['actions', 'cardio'].forEach(key => { content[key] = content[key].filter(item => Object.keys(item).some(k => String(item[k]).trim())); });
      const textKeys = preFields.map(f => f.key).concat(['result', 'intensity', 'nextPlan', 'nextTime']);
      if (!content.actions.length && !content.cardio.length && !textKeys.some(key => content[key].trim())) {
        return uni.showToast({ title: '请先填写训练计划', icon: 'none' });
      }
      this.saving = true;
      const seq = this.requestSeq;
      try {
        const data = await saveTrainingPlan({ appointmentId: this.appointmentId, version: this.version, content: JSON.stringify(content) });
        if (seq !== this.requestSeq) return;
        this.form = Object.assign(emptyForm(), data.content);
        this.version = data.version;
        this.updatedAt = data.updatedAt;
        this.editing = false;
        uni.showToast({ title: '保存成功', icon: 'success' });
        uni.pageScrollTo({ scrollTop: 0, duration: 200 });
      } catch (e) {
        if (seq === this.requestSeq) uni.showModal({ title: '保存失败', content: e.message || '请稍后重试', showCancel: false });
      } finally { if (seq === this.requestSeq) this.saving = false; }
    }
  }
};
</script>
<style lang="scss" scoped>
.plan-page { min-height:100vh; background:#f4f4f6; padding:24rpx 24rpx 160rpx; box-sizing:border-box; color:#292d36; }
.card { background:#fff; padding:28rpx; border-radius:20rpx; margin-bottom:22rpx; }
.title { font-size:32rpx; font-weight:700; margin-bottom:22rpx; }
.meta { font-size:24rpx; color:#8a8f99; margin-top:12rpx; word-break:break-all; }
.badge { display:inline-block; color:#18945b; background:#e9f7ee; padding:6rpx 16rpx; border-radius:12rpx; font-size:23rpx; margin-top:16rpx; }
.field { display:flex; align-items:flex-start; margin-top:20rpx; font-size:27rpx; gap:16rpx; }
.label { width:172rpx; flex-shrink:0; line-height:48rpx; color:#626874; }
.field textarea, .field input { flex:1; min-width:0; width:100%; background:#f8f9fb; border:1rpx solid #e4e6ec; border-radius:10rpx; padding:12rpx; font-size:27rpx; box-sizing:border-box; }
.field input { height:70rpx; }
.value { flex:1; min-width:0; white-space:pre-wrap; word-break:break-word; font-size:27rpx; line-height:48rpx; }
.entry { background:#fafafb; border-radius:14rpx; padding:20rpx; margin-bottom:20rpx; }
.entry-head { display:flex; justify-content:space-between; font-size:27rpx; font-weight:600; }
.remove { color:#ec654a; font-weight:400; padding:4rpx 8rpx; }
.add { color:#ff7a2f; border:1rpx solid #ff7a2f; background:#fff; font-size:27rpx; margin-top:20rpx; }
.long-text { width:100%; min-height:100rpx; box-sizing:border-box; padding:16rpx; border:1rpx solid #e4e6ec; border-radius:10rpx; font-size:27rpx; }
.choices { display:flex; flex-wrap:wrap; gap:12rpx; }
.choices text { padding:10rpx 16rpx; border:1rpx solid #ddd; border-radius:30rpx; }
.choices .selected { background:#ff7a2f; color:#fff; border-color:#ff7a2f; }
.footer { position:fixed; bottom:0; left:0; right:0; padding:20rpx 24rpx calc(20rpx + env(safe-area-inset-bottom)); background:#fff; }
.primary { background:#ff7a2f; color:#fff; font-size:30rpx; }
.empty { text-align:center; padding:60rpx 10rpx; color:#8a8f99; font-size:26rpx; }
</style>
