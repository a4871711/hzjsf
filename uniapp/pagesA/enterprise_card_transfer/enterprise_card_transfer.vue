<template>
  <view class="page">
    <view v-if="loading" class="empty">加载中...</view>
    <view v-else-if="error" class="empty" @click="load">{{error}} · 点击重试</view>
    <view v-else-if="card">
      <view v-if="Number(card.status) === 1" class="result">
        <view class="check">✓</view><view class="result-title">{{isRecipient ? '企业团购卡已到账' : '企业团购卡已转赠'}}</view>
        <view class="muted">{{isRecipient ? '会员权益已生效，无需再次确认' : '对方会员有效期已更新'}}</view>
      </view>
      <view class="hero"><view><text class="name">企业团购卡</text><text class="days">{{card.days}}天</text><text class="muted small">卡号：{{card.cardNo}}</text></view><text class="tag">{{Number(card.status) === 0 ? '待生效' : '已转赠'}}</text></view>
      <view v-if="Number(card.status) === 0">
        <view class="panel"><view class="section-title">接收方手机号</view><view class="lookup"><input type="number" v-model="recipientPhone" :disabled="submitting" maxlength="11" placeholder="输入对方会员手机号" @input="invalidate" /><button size="mini" class="orange-button" :loading="lookingUp" :disabled="submitting || lookingUp" @click="lookup">查询</button></view><view class="muted small">输入对方注册手机号，查询并核对姓名后转赠。</view></view>
        <view v-if="preview" class="panel"><view class="section-title">{{preview.nickname || '未命名会员'}}</view><view class="muted">会员ID：{{preview.userId}}</view><view class="divider" /><view class="row"><text>当前会员有效期至</text><text>{{preview.oldValidityDate || '无有效会员卡'}}</text></view><view class="row"><text>本次增加</text><text>{{card.days}}天</text></view><view class="row"><text>转赠后有效期至</text><text class="orange">{{preview.newValidityDate}}</text></view></view>
        <button class="primary" :disabled="!preview || submitting || lookingUp" :loading="submitting" @click="confirm">{{submitting ? '转赠中...' : '下一步'}}</button>
      </view>
      <view v-else>
        <view class="panel"><view class="row"><text>赠送人</text><text>{{card.ownerName || '会员'}}（ID：{{card.ownerId}}）</text></view><view class="row"><text>接收方</text><text>{{card.recipientName || '会员'}}（ID：{{card.recipientId}}）</text></view><view class="row"><text>原到期日</text><text>{{card.oldValidityDate || '无有效会员卡'}}</text></view><view class="row"><text>到账后到期日</text><text class="orange">{{card.newValidityDate}}</text></view><view class="row"><text>转赠时间</text><text>{{card.transferredAt}}</text></view></view>
        <view class="notice">{{card.oldValidityDate ? '已自动叠加会员时长，无需接收方再次确认。' : '转赠成功后会员卡立即生效，无需接收方再次确认。'}}</view>
        <view class="muted small">这里显示本次转赠完成时的有效期；最新会员有效期请在“我的”查看。</view>
        <button class="primary" @click="backToCards">返回企业团购卡</button>
        <button v-if="isRecipient" class="secondary" @click="goMy">查看我的会员卡</button>
      </view>
    </view>
    <view v-if="confirmVisible && preview" class="overlay" @click="closeConfirm"><view class="dialog" @click.stop>
      <view class="dialog-title">确认转赠</view><view class="dialog-copy">将这张企业团购卡转赠给{{preview.nickname || '该会员'}}？</view>
      <view class="row"><text>接收方手机号</text><text>{{queriedPhone}}</text></view>
      <view class="row"><text>接收方ID</text><text>{{preview.userId}}</text></view><view class="row"><text>卡片权益</text><text>{{card.days}}天</text></view><view class="row"><text>预计到期日</text><text class="orange">{{preview.newValidityDate}}</text></view>
      <view class="notice">确认后立即为对方开通或叠加会员时长。</view><view class="dialog-actions"><button :disabled="submitting" @click="closeConfirm">取消</button><button class="orange-button" :disabled="submitting" :loading="submitting" @click="transfer">确认转赠</button></view>
    </view></view>
  </view>
</template>
<script>
import { getEnterpriseCard, previewEnterpriseGift, transferEnterpriseCard } from '@/api/enterprise-card';
export default {
  data() { return { cardId: '', card: null, loading: true, error: '', recipientPhone: '', queriedPhone: '', preview: null, lookingUp: false, submitting: false, confirmVisible: false, seq: 0, lookupSeq: 0 }; },
  computed: { isRecipient() { const u = this.$store.state.userinfo || {}; return this.card && String(this.card.recipientId) === String(u.userId); } },
  onLoad(options) { this.cardId = options.id || ''; this.load(); },
  onUnload() { this.seq++; this.lookupSeq++; },
  methods: {
    toast(e) { uni.showToast({title: (e && e.message) || '操作失败，请重试', icon: 'none', duration: 3000}); },
    async load() {
      const seq = ++this.seq; this.loading = true; this.error = '';
      try { const card = await getEnterpriseCard(this.cardId); if (seq !== this.seq) return; this.card = card; uni.setNavigationBarTitle({title: Number(card.status) === 0 ? '转赠企业团购卡' : '企业团购卡详情'}); }
      catch (e) { if (seq === this.seq) this.error = e.message || '加载失败'; }
      finally { if (seq === this.seq) this.loading = false; }
    },
    invalidate() { this.lookupSeq++; this.preview = null; this.queriedPhone = ''; this.lookingUp = false; this.confirmVisible = false; },
    async lookup() {
      if (this.submitting || this.lookingUp) return;
      this.invalidate();
      if (!/^1[3-9][0-9]{9}$/.test(this.recipientPhone)) return this.toast(new Error('请输入正确的11位手机号'));
      const phone = this.recipientPhone; const seq = ++this.lookupSeq; this.lookingUp = true;
      try { const result = await previewEnterpriseGift({cardId: this.cardId, recipientPhone: phone}); if (seq === this.lookupSeq && phone === this.recipientPhone) { this.preview = result; this.queriedPhone = phone; } }
      catch (e) { if (seq === this.lookupSeq) this.toast(e); }
      finally { if (seq === this.lookupSeq) this.lookingUp = false; }
    },
    confirm() { if (this.preview && !this.submitting && this.queriedPhone === this.recipientPhone) this.confirmVisible = true; },
    closeConfirm() { if (!this.submitting) this.confirmVisible = false; },
    async transfer() {
      if (this.submitting || !this.preview || this.queriedPhone !== this.recipientPhone) return;
      this.submitting = true; const seq = this.seq;
      try { const result = await transferEnterpriseCard({cardId: this.cardId, recipientId: this.preview.userId});
        if (seq !== this.seq) return; this.card = result; this.confirmVisible = false; this.preview = null; uni.setNavigationBarTitle({title: '转赠成功'});
      } catch (e) { if (seq === this.seq) this.toast(e); }
      finally { if (seq === this.seq) this.submitting = false; }
    },
    backToCards() { uni.redirectTo({url: '/pagesA/enterprise_card/enterprise_card?view=' + (this.isRecipient ? 'received' : 'given')}); },
    goMy() { uni.switchTab({url: '/pages/my/my'}); }
  }
};
</script>
<style scoped>
.page{min-height:100vh;background:#f7f8fa;padding:30rpx;box-sizing:border-box;color:#242833}.hero{display:flex;justify-content:space-between;align-items:center;padding:30rpx;border-radius:22rpx;background:linear-gradient(120deg,#fff1e4,#fff9f3)}.hero>view{flex:1;min-width:0}.hero text{display:block}.name{font-size:35rpx;font-weight:700}.days{font-size:32rpx;font-weight:600;margin:12rpx 0}.muted{color:#92959c;font-size:26rpx;line-height:1.7;word-break:break-all}.small{font-size:23rpx;margin-top:14rpx}.tag{font-size:24rpx;color:#ff7a2f;border:1px solid #ffb785;border-radius:14rpx;padding:8rpx 18rpx;margin-left:12rpx}.panel{background:#fff;border-radius:22rpx;padding:28rpx;margin-top:24rpx}.section-title{font-size:31rpx;font-weight:600;margin-bottom:20rpx}.lookup{display:flex;align-items:center;gap:16rpx}.lookup input{height:86rpx;background:#f7f8fa;border:1px solid #e4e7ed;border-radius:12rpx;padding:0 20rpx;min-width:0;flex:1;font-size:30rpx}.orange-button{background:#ff7a2f;color:#fff}.lookup button{height:86rpx;line-height:86rpx;flex-shrink:0}.divider{height:1px;background:#f0f1f4;margin:24rpx 0}.row{display:flex;justify-content:space-between;gap:20rpx;font-size:27rpx;line-height:1.8;margin:16rpx 0}.row>text:first-child{flex-shrink:0;color:#888}.row>text:last-child{text-align:right;word-break:break-all}.orange{color:#ff7a2f;font-weight:600}.primary{margin-top:36rpx;background:#ff7a2f;color:white;border-radius:16rpx;font-size:31rpx}.primary[disabled]{background:#f5c4a7;color:#fff}.secondary{margin-top:20rpx;background:#fff;color:#ff7a2f;font-size:28rpx}.notice{padding:22rpx;background:#fff2e4;border-radius:16rpx;color:#9c6327;font-size:25rpx;line-height:1.7;margin:24rpx 0}.empty{text-align:center;color:#999;padding:70rpx 0}.result{text-align:center;padding:30rpx 0 45rpx}.check{margin:0 auto 25rpx;border-radius:50%;background:#e1f5e7;color:#42b96b;font-size:65rpx;line-height:100rpx;width:100rpx;height:100rpx}.result-title{font-size:37rpx;font-weight:700;margin-bottom:12rpx}.overlay{position:fixed;top:0;right:0;bottom:0;left:0;background:rgba(0,0,0,.5);display:flex;align-items:center;justify-content:center;z-index:1000}.dialog{width:610rpx;box-sizing:border-box;background:white;border-radius:24rpx;padding:32rpx}.dialog-title{text-align:center;font-size:36rpx;font-weight:700}.dialog-copy{text-align:center;line-height:1.7;font-size:28rpx;padding:26rpx 0}.dialog-actions{display:flex;gap:18rpx}.dialog-actions button{flex:1;font-size:28rpx}
</style>
