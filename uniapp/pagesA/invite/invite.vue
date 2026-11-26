<template>
  <view class="invite-page">
    <view class="hero"><view class="title">{{activity ? activity.title : '邀请好友有礼'}}</view><view>好友健身，你享好礼</view></view>
    <view v-if="error" class="error" @click="load">{{error}}，点击重试</view>
    <view v-if="loading" class="panel">加载中…</view>
    <view v-else>
      <!-- 参与入口放在奖励列表前，避免活动档位较多时需要滑到底部。 -->
      <view v-if="activity && !loggedIn" class="panel">
        <view v-if="incomingCode" class="hint">通过此分享注册，将绑定本次邀请关系；已有账号不会被计作新人。</view>
        <button class="primary" @click="login">{{incomingCode ? '注册并参与活动' : '登录查看邀请奖励'}}</button>
      </view>
      <view v-if="loggedIn" class="panel">
        <view v-if="member">当前活动成功邀请 <text class="count">{{member.successCount || 0}}</text> 人</view>
        <view v-if="member && member.lastError" class="error">{{member.lastError}}，系统会自动重试。</view>
        <view v-if="activity && !eligible" class="hint">当前会员卡不满足邀请条件，恢复有效会员卡后可参与。</view>
        <button v-if="activity && eligible && !shareCode" class="primary" :loading="sharing" :disabled="sharing" @click="prepareShare">生成邀请链接</button>
        <button v-if="activity && eligible && shareCode" class="primary" open-type="share">分享给微信好友</button>
        <view class="hint">奖励通常在购卡成功后1分钟内到账，可刷新查看。每个新人只计一次。</view>
      </view>
      <view v-if="activity" class="panel">
        <view class="heading">活动奖励</view>
        <view v-for="tier in activity.tiers" :key="tier.id" class="tier">
          <view class="count">累计成功邀请{{tier.thresholdCount}}人</view>
          <view v-if="tier.rewardDays">奖励健身时长 {{tier.rewardDays}} 天</view>
          <view v-if="tier.couponQuantity">{{tier.couponName}} × {{tier.couponQuantity}}张（到账后{{tier.validDays}}天有效）</view>
          <view v-if="tier.couponQuantity" class="hint">{{tier.couponType === 2 ? tier.discountRate + '折' : '减' + tier.discountAmount + '元'}} · {{Number(tier.useThresholdAmount) > 0 ? '满' + tier.useThresholdAmount + '元可用' : '无金额门槛'}}</view>
        </view>
        <view class="hint">每档达标只奖励一次，各档累加。有效会员邀请新人，新人通过分享链接注册后首次付费购买月卡或更长周期会员卡时核对并计入成功人数。次卡、零元购卡不计入。</view>
        <view class="hint">邀请人需保持会员卡有效且未停卡。健身天数增加到当前有效会员卡；优惠券可在“我的优惠券”查看，使用门槛和范围以券规则为准。</view>
      </view>
      <view v-else class="panel">该邀请活动已下架或暂未开始。</view>
      <view v-if="loggedIn" class="panel">
        <view class="heading">邀请记录</view>
        <view v-for="(item,index) in relations" :key="index" class="record">{{item.friendName}} · {{Number(item.succeeded) ? '已成功购卡' : (item.assessmentNote || '已注册，待满足购卡条件')}}<view class="hint">{{item.createTime}}</view></view>
        <view v-if="!relations.length" class="hint">暂无邀请记录</view>
      </view>
      <view v-if="loggedIn" class="panel">
        <view class="heading">奖励记录</view>
        <view v-for="item in rewards" :key="item.id" class="record">
          <view>{{item.title}} · 达到{{item.thresholdCount}}人</view>
          <view v-if="item.rewardDays">健身时长 +{{item.rewardDays}}天，到期日 {{item.afterExpiry}}</view>
          <view v-if="item.couponQuantity">{{item.couponName}} × {{item.couponQuantity}}张</view>
          <view class="hint">{{item.createTime}}</view>
        </view>
        <view v-if="!rewards.length" class="hint">暂无奖励记录</view>
      </view>
    </view>
  </view>
</template>
<script>
import { rememberFriendInvite } from '@/common/utils/friend-invite';
import { getInviteActivity, getMyInvitations, createInviteShare } from '@/api/friend-invite';
export default {
  data() { return { activity: null, loggedIn: false, member: null, eligible: false, relations: [], rewards: [], incomingCode: '', shareCode: '', loading: false, sharing: false, error: '', version: 0, disposed: false }; },
  onLoad(options) { this.incomingCode = /^[a-f0-9]{32}$/.test(options.inviteCode || '') ? options.inviteCode : ''; rememberFriendInvite(this.incomingCode); this.syncShare(); },
  onShow() { this.load(); },
  onUnload() { this.disposed = true; this.version++; },
  onPullDownRefresh() { this.load().finally(() => uni.stopPullDownRefresh()); },
  computed: {
    inviteShareCode() { return this.shareCode || this.incomingCode; }
  },
  watch: {
    inviteShareCode() { this.syncShare(); },
    activity() { this.syncShare(); }
  },
  onShareAppMessage() { return this.inviteShare(); },
  onShareTimeline() {
    return { title: this.activity ? this.activity.title : '邀请好友有礼',
      query: this.inviteShareCode ? 'inviteCode=' + this.inviteShareCode : '' };
  },
  methods: {
    inviteShare() {
      return { title: this.activity ? this.activity.title : '邀请好友有礼',
        path: '/pagesA/invite/invite' + (this.inviteShareCode ? '?inviteCode=' + this.inviteShareCode : ''),
        query: this.inviteShareCode ? 'inviteCode=' + this.inviteShareCode : '' };
    },
    syncShare() {
      // 同步全局分享 mixin，确保分享回调合并时也使用带邀请码的路径。
      this.share = Object.assign({}, this.share || {}, this.inviteShare());
      // 无邀请码时关闭右上角分享，避免绕过“生成邀请链接”发出无归因链接。
      // #ifdef MP-WEIXIN
      if (this.inviteShareCode) uni.showShareMenu({ menus: ['shareAppMessage', 'shareTimeline'] });
      else uni.hideShareMenu({ menus: ['shareAppMessage', 'shareTimeline'] });
      // #endif
    },
    async load() {
      const v = ++this.version; this.loading = true; this.error = ''; this.loggedIn = !!uni.getStorageSync('token');
      // 刷新失败或切换账号时不继续显示上一轮的奖励、资格和分享码。
      this.activity = null; this.member = null; this.eligible = false; this.relations = []; this.rewards = []; this.shareCode = '';
      try {
        if (this.loggedIn) {
          const data = await getMyInvitations(); if (this.disposed || v !== this.version) return;
          this.activity = data.activity; this.member = data.member; this.eligible = data.eligible; this.relations = data.relations || []; this.rewards = data.rewards || [];
          if (this.member && this.eligible) this.shareCode = this.member.inviteCode;
        } else {
          const activity = await getInviteActivity(this.incomingCode); if (this.disposed || v !== this.version) return; this.activity = activity;
        }
      } catch (e) { if (!this.disposed && v === this.version) this.error = e.message || '加载失败'; }
      finally { if (v === this.version) this.loading = false; }
    },
    login() {
      if (this.incomingCode && this.activity) uni.setStorageSync('friendInvitePending', {code: this.incomingCode, savedAt: Date.now()});
      uni.navigateTo({url: '/pagesA/login/login'});
    },
    async prepareShare() {
      if (this.sharing || this.loading || !this.activity || !this.eligible) return;
      const v = this.version; this.sharing = true;
      try { const member = await createInviteShare(); if (!this.disposed && v === this.version && this.activity && String(member.activityId) === String(this.activity.id)) { this.member = member; this.shareCode = member.inviteCode; } }
      catch (e) { if (!this.disposed && v === this.version) uni.showToast({title: e.message || '暂无法邀请', icon: 'none'}); }
      finally { this.sharing = false; }
    }
  }
};
</script>
<style scoped>
.invite-page { padding: 24rpx; min-height: 100vh; background: #fff5ee; box-sizing: border-box; }
.hero { padding: 45rpx 20rpx; color: #b84010; text-align: center; font-size: 28rpx; }
.title { font-size: 44rpx; font-weight: bold; margin-bottom: 15rpx; }
.panel { background: white; border-radius: 20rpx; padding: 28rpx; margin-bottom: 24rpx; font-size: 28rpx; line-height: 1.8; }
.heading { font-size: 32rpx; font-weight: bold; margin-bottom: 20rpx; }
.tier,.record { padding: 20rpx 0; border-bottom: 1px solid #f2e9e3; }
.count { color: #dd541a; font-weight: bold; }
.hint { color: #888; font-size: 24rpx; margin: 14rpx 0; }
.primary { background: #dd541a; color: white; margin-top: 20rpx; border-radius: 40rpx; font-size: 30rpx; }
.error { color: #b84010; background: #fff1e0; padding: 20rpx; font-size: 26rpx; }
</style>
