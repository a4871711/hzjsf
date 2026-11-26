package com.dlc.modules.api.service.impl;

import com.dlc.common.exception.RRException;
import com.dlc.modules.api.dao.CoachApiDao;
import com.dlc.modules.api.dao.PrivateTrainingPlanDao;
import com.dlc.modules.api.dao.PtPrivateAppointmentDao;
import com.dlc.modules.api.entity.PtPrivateAppointmentEntity;
import com.dlc.modules.api.service.PrivateTrainingPlanService;
import com.dlc.modules.sys.dao.SysPrivateAppointmentDao;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** 每条预约独立备课；计划保存不参与扣课和结算。 */
@Service("privateTrainingPlanService")
public class PrivateTrainingPlanServiceImpl implements PrivateTrainingPlanService {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int MAX_CONTENT_LENGTH = 60000;
    private static final int MAX_ITEMS = 30;
    private static final int STATUS_CANCELLED = 2;
    private static final int STATUS_NO_SHOW = 4;
    private static final String[] PRE_FIELDS = {"physical", "sleep", "precautions", "diet", "warmup", "pain", "stretch", "target"};
    @Autowired private CoachApiDao coachApiDao;
    @Autowired private PtPrivateAppointmentDao appointmentDao;
    @Autowired private PrivateTrainingPlanDao planDao;
    @Autowired private SysPrivateAppointmentDao sysAppointmentDao;

    @Override
    public Map<String, Object> detail(Long userId, Long appointmentId) {
        PtPrivateAppointmentEntity appointment = requireOwned(userId, appointmentId, false);
        Map<String, Object> result = response(planDao.find(appointmentId));
        result.put("appointment", planDao.appointment(appointmentId));
        result.put("editable", editable(appointment));
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> save(Long userId, Long appointmentId, Integer version, String content) {
        if (version == null || version < 0) throw new RRException("缺少有效的计划版本，请重新进入页面");
        String normalized = normalize(content);
        // 固定先锁预约再锁计划，与取消、改签串行；数据库唯一键保证每次预约只有一份计划。
        PtPrivateAppointmentEntity appointment = requireOwned(userId, appointmentId, true);
        if (!editable(appointment)) throw new RRException("已取消或爽约的预约仅可查看训练计划");
        Map<String, Object> current = planDao.lock(appointmentId);
        int currentVersion = current == null ? 0 : ((Number) current.get("version")).intValue();
        // 网络超时重试同一内容直接返回，旧版本的不同内容必须拒绝覆盖。
        if (current != null && normalized.equals(current.get("content"))) return response(current);
        if (currentVersion != version) throw new RRException("训练计划已被修改，请保留填写内容，重新进入页面后再编辑");
        int changed = current == null ? planDao.insert(appointmentId, normalized, userId)
                : planDao.update(appointmentId, normalized, userId, version);
        if (changed != 1) throw new RRException("保存失败，请重新进入页面后重试");
        return response(planDao.find(appointmentId));
    }

    @Override
    public Map<String, Object> detailForAdmin(Long appointmentId, String storeIds) {
        if (appointmentId == null || sysAppointmentDao.countInScope(appointmentId, storeIds) == 0) {
            throw new RRException("预约记录不存在或无权查看");
        }
        return response(planDao.find(appointmentId));
    }

    private PtPrivateAppointmentEntity requireOwned(Long userId, Long id, boolean lock) {
        if (userId == null || id == null || id <= 0) throw new RRException("缺少预约信息");
        Map<String, Object> coach = coachApiDao.queryBoundCoachByUserId(userId);
        if (coach == null || !(coach.get("id") instanceof Number)) throw new RRException("当前账号未绑定正常状态的私教");
        PtPrivateAppointmentEntity appointment = lock ? appointmentDao.selectForUpdate(id) : appointmentDao.queryObject(id);
        Long coachId = ((Number) coach.get("id")).longValue();
        if (appointment == null || !Objects.equals(coachId, appointment.getCoachId())) {
            throw new RRException("预约记录不存在或无权操作");
        }
        return appointment;
    }

    private boolean editable(PtPrivateAppointmentEntity appointment) {
        Integer status = appointment.getAppointmentStatus();
        return status != null && status != STATUS_CANCELLED && status != STATUS_NO_SHOW;
    }

    private Map<String, Object> response(Map<String, Object> row) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("version", row == null ? 0 : row.get("version"));
        result.put("updatedAt", row == null ? null : row.get("updatedAt"));
        try {
            result.put("content", row == null ? null : JSON.readValue((String) row.get("content"), Map.class));
        } catch (IOException e) {
            throw new RRException("训练计划数据异常，请联系管理员", e);
        }
        return result;
    }

    /** 白名单文本字段与有限条目，禁止把任意客户端对象直接作为表单保存。 */
    private String normalize(String content) {
        if (content == null || content.length() > MAX_CONTENT_LENGTH) throw new RRException("训练计划为空或内容过长");
        JsonNode source;
        try { source = JSON.readTree(content); }
        catch (IOException e) { throw new RRException("训练计划格式不正确"); }
        if (source == null || !source.isObject()) throw new RRException("训练计划格式不正确");
        ObjectNode clean = JSON.createObjectNode();
        for (String key : PRE_FIELDS) copyText(source, clean, key, 500);
        copyText(source, clean, "result", 2000);
        copyText(source, clean, "intensity", 10);
        copyText(source, clean, "nextPlan", 2000);
        copyText(source, clean, "nextTime", 100);
        String intensity = clean.get("intensity").asText();
        if (!intensity.isEmpty() && !"一般".equals(intensity) && !"适中".equals(intensity) && !"很累".equals(intensity)) {
            throw new RRException("请选择有效的运动强度");
        }
        copyItems(source, clean, "actions", new String[]{"part", "sets", "comment"});
        copyItems(source, clean, "cardio", new String[]{"name", "duration", "distance", "speed", "calories"});
        boolean hasContent = false;
        for (JsonNode value : clean) {
            if (value.isArray() ? value.size() > 0 : !value.asText().isEmpty()) hasContent = true;
        }
        if (!hasContent) throw new RRException("请先填写训练计划");
        return clean.toString();
    }

    private void copyText(JsonNode source, ObjectNode target, String key, int max) {
        JsonNode value = source.get(key);
        if (value != null && !value.isNull() && !value.isTextual()) throw new RRException("训练计划字段必须为文字");
        String text = value == null || value.isNull() ? "" : value.asText().trim();
        if (text.length() > max) throw new RRException("训练计划单项内容过长，最多" + max + "字");
        target.put(key, text);
    }

    private void copyItems(JsonNode source, ObjectNode target, String key, String[] fields) {
        ArrayNode items = target.putArray(key);
        JsonNode values = source.get(key);
        if (values == null || values.isNull()) return;
        if (!values.isArray() || values.size() > MAX_ITEMS) throw new RRException("训练动作和有氧运动各最多30条");
        for (JsonNode value : values) {
            if (!value.isObject()) throw new RRException("训练条目格式不正确");
            ObjectNode item = JSON.createObjectNode();
            boolean hasContent = false;
            for (String field : fields) {
                copyText(value, item, field, 500);
                if (!item.get(field).asText().isEmpty()) hasContent = true;
            }
            if (hasContent) items.add(item);
        }
    }
}
