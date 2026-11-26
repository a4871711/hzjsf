<template>
  <div>
    <el-alert title="邀请新人完成注册并付费购买月卡或更长周期会员卡后计入人数。每个档位累加奖励、只发一次；优惠券和健身天数可同时配置。" type="info" :closable="false" />
    <el-button v-if="checkBtn('sys:friendInvite:save')" type="primary" style="margin: 16px 0" @click="open()">新建好友有礼规则</el-button>
    <el-button @click="load">刷新</el-button>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-table :data="activities" v-loading="loading" border>
      <el-table-column prop="id" label="ID" width="80" /><el-table-column prop="title" label="活动名称" />
      <el-table-column prop="participantCount" label="参与分享会员数" width="150" />
      <el-table-column label="状态" width="100"><template slot-scope="s">{{s.row.status === 1 ? '上架' : '下架'}}</template></el-table-column>
      <el-table-column label="操作" width="220"><template slot-scope="s">
        <el-button v-if="checkBtn('sys:friendInvite:save')" size="mini" type="primary" @click="open(s.row)">编辑 / 上下架</el-button>
        <el-button size="mini" @click="records(s.row)">奖励记录</el-button>
      </template></el-table-column>
    </el-table>
    <el-dialog :title="editingId ? '编辑好友有礼规则' : '新建好友有礼规则'" :visible.sync="visible" width="880px" :close-on-click-modal="false" :show-close="!saving" :close-on-press-escape="!saving">
      <el-alert v-if="frozen" title="已有会员参与，奖励档位已锁定。可修改活动名称或上下架；调整奖励请新建活动。" :closable="false" type="warning" />
      <el-form label-width="100px" v-loading="editing" :disabled="saving || editing || detailFailed">
        <el-form-item label="活动名称"><el-input v-model="form.title" maxlength="100" :disabled="saving" /></el-form-item>
        <el-form-item label="奖励档位">
          <div v-for="(tier,index) in form.tiers" :key="index" class="tier">
            <div>累计邀请 <el-input-number v-model="tier.thresholdCount" :min="1" :max="10000" :precision="0" :disabled="frozen || saving" size="small" /> 人</div>
            <div>奖励健身天数 <el-input-number v-model="tier.rewardDays" :min="0" :max="365" :precision="0" :disabled="frozen || saving" size="small" /> 天（0表示不送）</div>
            <div>奖励优惠券
              <el-select v-model="tier.couponKey" clearable filterable remote :remote-method="searchCoupons" :loading="optionLoading" :disabled="frozen || saving" placeholder="搜索优惠券管理中的券名称" @change="couponChanged(tier)">
                <el-option v-for="c in mergedOptions" :key="optionKey(c)" :label="c.couponName" :value="optionKey(c)" />
              </el-select>
              <el-input-number v-model="tier.couponQuantity" :min="tier.couponId ? 1 : 0" :max="100" :precision="0" :disabled="frozen || saving || !tier.couponId" size="small" /> 张
              <el-button type="text" :disabled="frozen || saving || form.tiers.length === 1" @click="form.tiers.splice(index,1)">删除档位</el-button>
            </div>
          </div>
          <el-button :disabled="frozen || saving || form.tiers.length >= 20" @click="addTier">添加奖励档位</el-button>
        </el-form-item>
        <el-form-item label="状态"><el-radio-group v-model="form.status" :disabled="saving"><el-radio :label="1">上架</el-radio><el-radio :label="0">下架</el-radio></el-radio-group></el-form-item>
        <el-form-item><span class="hint">例如：满1人送2天、满2人再送3天，累计2人共得5天。一次只上架一个活动。</span></el-form-item>
      </el-form>
      <el-alert v-if="dialogError" :title="dialogError" type="error" :closable="false" />
      <span slot="footer"><el-button v-if="detailFailed" @click="retryDetail">重新加载</el-button><el-button :disabled="saving" @click="visible=false">取消</el-button><el-button type="primary" :loading="saving" :disabled="editing || detailFailed" @click="save">确定</el-button></span>
    </el-dialog>
    <el-dialog :title="recordTitle" :visible.sync="recordVisible" width="900px">
      <el-alert title="显示最近100位参与会员。发放异常系统每5分钟重试；会员恢复有效会员卡后可继续发放健身天数。" type="info" :closable="false" />
      <el-alert v-if="recordError" :title="recordError" type="error" :closable="false" />
      <el-table :data="recordRows" v-loading="recordLoading" border>
        <el-table-column prop="memberId" label="邀请会员ID" /><el-table-column prop="registeredCount" label="注册人数" /><el-table-column prop="successCount" label="成功购卡人数" />
        <el-table-column prop="rewardDays" label="已送天数" /><el-table-column prop="couponQuantity" label="已送券张数" /><el-table-column prop="lastError" label="待处理原因" min-width="220" />
      </el-table>
    </el-dialog>
  </div>
</template>
<script>
import http from '@/utils/httpRequest';
const tier = n => ({ thresholdCount: n, rewardDays: 0, couponId: null, couponSource: 'sys', couponKey: null, couponQuantity: 0 });
const blank = () => ({ id: null, title: '邀请好友有礼', status: 0, participantCount: 0, tiers: [tier(1)] });
async function call(path, data = {}, write = false) {
  const c = {url: http.adornUrl('/sys/friendInvite/' + path), method: write ? 'post' : 'get'};
  if (write) { c.contentType = 'json'; c.data = http.adornData(data, false, 'json'); } else c.params = http.adornParams(data);
  const res = await http(c); if (!res || res.code !== 0) throw new Error((res && res.msg) || '操作失败'); return res;
}
export default {
  data() { return { activities: [], loading: false, error: '', visible: false, form: blank(), editing: false, editingId: null, detailFailed: false, saving: false, dialogError: '', options: [], optionLoading: false, version: 0, optionVersion: 0, recordVersion: 0, disposed: false, recordVisible: false, recordTitle: '', recordRows: [], recordLoading: false, recordError: '' }; },
  computed: {
    frozen() { return this.form.participantCount > 0; },
    mergedOptions() { const result = this.options.slice(); this.form.tiers.forEach(t => { if (t.couponId && !result.some(c => this.optionKey(c) === this.optionKey(t))) result.push({couponId: t.couponId, couponSource: t.couponSource, couponName: t.couponName || ('优惠券 #' + t.couponId)}); }); return result; }
  },
  mounted() { this.load(); },
  beforeDestroy() { this.disposed = true; this.version++; this.optionVersion++; this.recordVersion++; },
  methods: {
    async load() { this.loading = true; this.error = ''; try { const r = await call('list'); if (!this.disposed) this.activities = r.list || []; } catch (e) { this.error = e.message || '加载失败'; } finally { this.loading = false; } },
    async open(row) {
      const version = ++this.version; this.form = blank(); this.visible = true; this.dialogError = ''; this.editingId = row ? row.id : null; this.editing = !!row; this.detailFailed = false; this.searchCoupons();
      if (!row) return;
      try { const r = await call('info', {id: row.id}); if (version === this.version && this.visible && !this.disposed) { r.activity.tiers.forEach(t => { t.couponKey = t.couponId ? this.optionKey(t) : null; }); this.form = r.activity; } }
      catch (e) { if (version === this.version && this.visible && !this.disposed) { this.detailFailed = true; this.dialogError = e.message || '详情加载失败，请重新加载'; } }
      finally { if (version === this.version && !this.disposed) this.editing = false; }
    },
    retryDetail() { if (this.editingId && !this.editing) return this.open({ id: this.editingId }); },
    async searchCoupons(keyword = '') { const v = ++this.optionVersion; this.optionLoading = true; try { const r = await call('options', {keyword}); if (v === this.optionVersion) this.options = r.list || []; } catch (e) { this.dialogError = e.message || '优惠券加载失败，请重新搜索'; } finally { if (v === this.optionVersion) this.optionLoading = false; } },
    optionKey(c) { return (c.couponSource || 'sys') + ':' + c.couponId; },
    couponChanged(t) { const parts = (t.couponKey || '').split(':'); t.couponSource = parts[0] || 'sys'; t.couponId = parts[1] ? Number(parts[1]) : null; t.couponQuantity = t.couponId ? Math.max(1,t.couponQuantity) : 0; },
    addTier() { this.form.tiers.push(tier(Math.max(...this.form.tiers.map(t => Number(t.thresholdCount) || 0)) + 1)); },
    async save() {
      if (this.saving || this.editing || this.detailFailed) return; this.dialogError = '';
      if (!this.form.title.trim()) { this.dialogError = '请输入活动名称'; return; }
      const counts = new Set();
      for (const t of this.form.tiers) {
        if (!Number.isInteger(t.thresholdCount) || t.thresholdCount < 1 || t.thresholdCount > 10000 || counts.has(t.thresholdCount)) { this.dialogError = '邀请人数应为不重复的1到10000整数'; return; }
        counts.add(t.thresholdCount);
        if (!Number.isInteger(t.rewardDays) || t.rewardDays < 0 || t.rewardDays > 365 || !Number.isInteger(t.couponQuantity) || t.couponQuantity < 0 || t.couponQuantity > 100 || (!t.couponId && t.couponQuantity) || (t.couponId && !t.couponQuantity) || (!t.rewardDays && !t.couponQuantity)) { this.dialogError = '每档至少配置一种奖励，检查健身天数和券张数'; return; }
      }
      this.saving = true;
      try { await call('save', this.form, true); if (!this.disposed) { this.visible = false; this.$message.success('保存成功'); this.load(); } }
      catch (e) { this.dialogError = e.message || '保存失败'; } finally { this.saving = false; }
    },
    async records(row) {
      const v = ++this.recordVersion; this.recordTitle = row.title + ' · 奖励记录'; this.recordRows = []; this.recordVisible = true; this.recordLoading = true; this.recordError = '';
      try { const r = await call('records', {id: row.id}); if (v === this.recordVersion) this.recordRows = r.list || []; }
      catch (e) { this.recordError = e.message || '记录加载失败'; } finally { if (v === this.recordVersion) this.recordLoading = false; }
    }
  }
};
</script>
<style scoped>
.tier { border: 1px solid #ebeef5; border-radius: 6px; padding: 12px; margin-bottom: 12px; }
.tier > div { margin-bottom: 8px; }
.hint { color: #909399; }
</style>
